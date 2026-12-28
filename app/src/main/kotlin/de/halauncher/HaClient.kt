package de.halauncher

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Ein Dashboard oder eine Entität zum Auswählen. */
data class HaChoice(val id: String, val title: String, val icon: String)

/**
 * Verbindung zu Home Assistant: Anmeldung, Live-Zustände der verwendeten Entitäten und Aktionen.
 * Verbunden ist sie nur, solange der Launcher sichtbar ist.
 */
class HaClient(context: Context, private val store: LayoutStore) {
    private val auth = HaAuth(context)
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val http = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).pingInterval(30, TimeUnit.SECONDS).build()

    var signedIn by mutableStateOf(auth.refreshToken() != null)
        private set
    var trustedUrls by mutableStateOf(auth.trustedUrls)
        private set
    /** Die Adresse der bestehenden Verbindung, sonst null. */
    var activeUrl by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    val states = mutableStateMapOf<String, EntityState>()

    private var connection: Job? = null
    private var socket: WebSocket? = null
    private var nextId = 1
    private val pending = HashMap<Int, CompletableDeferred<JSONObject>>()
    private var subscription = 0
    private var accessToken: String? = null
    private var accessUntil = 0L

    // ---- Anmeldung ----

    fun loginUrl(base: String, state: String): String = Uri.parse(base).buildUpon()
        .appendEncodedPath("auth/authorize")
        .appendQueryParameter("response_type", "code")
        .appendQueryParameter("client_id", CLIENT_ID)
        .appendQueryParameter("redirect_uri", REDIRECT)
        .appendQueryParameter("state", state)
        .build().toString()

    /** Tauscht den Code der Anmeldeseite gegen Token. [urls] dürfen sie danach verwenden. */
    suspend fun signIn(base: String, code: String, urls: List<String>) {
        val answer = token(base, "grant_type" to "authorization_code", "code" to code)
            ?: throw IOException(tr("Anmeldung abgelehnt", "Sign-in rejected"))
        auth.save(answer.getString("refresh_token"), urls)
        remember(answer)
        signedIn = true
        trustedUrls = auth.trustedUrls
        error = null
        restart()
    }

    fun signOut() {
        val refresh = auth.refreshToken()
        val base = (activeUrl ?: trustedUrls.firstOrNull())?.let { refreshBase(it, trustedUrls) }
        stop()
        auth.clear()
        accessToken = null
        signedIn = false
        trustedUrls = emptySet()
        states.clear()
        error = null
        // Das Token auch auf dem Server ungültig machen; klappt es nicht, verfällt es von selbst.
        if (refresh != null && base != null) scope.launch {
            runCatching { token(base, "action" to "revoke", "token" to refresh) }
        }
    }

    /** null, wenn der Server die Anmeldung ablehnt. */
    private suspend fun token(base: String, vararg fields: Pair<String, String>): JSONObject? = withContext(Dispatchers.IO) {
        val body = FormBody.Builder().add("client_id", CLIENT_ID)
        fields.forEach { body.add(it.first, it.second) }
        http.newCall(Request.Builder().url("$base/auth/token").post(body.build()).build()).execute().use { response ->
            when {
                response.code == 400 || response.code == 403 -> null
                !response.isSuccessful -> throw IOException("HTTP ${response.code}")
                else -> JSONObject(response.body.string().ifBlank { "{}" })
            }
        }
    }

    private fun remember(answer: JSONObject) {
        accessToken = answer.getString("access_token")
        accessUntil = System.currentTimeMillis() + (answer.optLong("expires_in", 1800) - 60) * 1000
    }

    /** Ein gültiges Zugriffstoken für [base] und seine Restlaufzeit in Sekunden. */
    suspend fun accessToken(base: String): Pair<String, Long>? {
        if (base !in trustedUrls) return null
        // Beide Adressen gehören zur selben Instanz, das Zugriffstoken gilt also für beide.
        if (accessToken == null || System.currentTimeMillis() >= accessUntil) {
            val refresh = auth.refreshToken() ?: return null
            val answer = token(refreshBase(base, trustedUrls), "grant_type" to "refresh_token", "refresh_token" to refresh)
            if (answer == null) {
                signOut()
                error = tr("Die Anmeldung ist abgelaufen.", "Your sign-in has expired.")
                return null
            }
            remember(answer)
        }
        return accessToken!! to (accessUntil - System.currentTimeMillis()) / 1000
    }

    // ---- Verbindung ----

    fun start() {
        if (connection?.isActive == true || !signedIn) return
        connection = scope.launch {
            var pause = 2_000L
            while (isActive) {
                val urls = connectOrder(store.data.homeAssistant.urls.filter { it in trustedUrls })
                if (urls.isEmpty()) error = tr("Neue Adresse in der Konfiguration: bitte erneut anmelden.", "New address in the configuration: please sign in again.")
                for (url in urls) {
                    try {
                        session(url) { pause = 2_000L }
                    } catch (e: CancellationException) {
                        if (!isActive) throw e
                        error = tr("Home Assistant antwortet nicht.", "Home Assistant is not responding.")
                    } catch (e: Exception) {
                        Log.w("HaLauncher", "Verbindung zu Home Assistant fehlgeschlagen: ${e.javaClass.simpleName}")
                        error = tr("Home Assistant ist nicht erreichbar.", "Home Assistant cannot be reached.")
                    } finally {
                        // Nach stop() ist schon aufgeräumt; später träfe es die neue Verbindung.
                        if (isActive) close()
                    }
                }
                delay(pause)
                pause = (pause * 2).coerceAtMost(60_000)
            }
        }
    }

    fun stop() {
        connection?.cancel()
        connection = null
        close()
    }

    /** Nach geänderten Adressen. */
    fun restart() {
        stop()
        start()
    }

    private fun close() {
        socket?.cancel()
        socket = null
        activeUrl = null
        pending.values.forEach { it.cancel() }
        pending.clear()
        subscription = 0
    }

    private suspend fun session(url: String, connected: () -> Unit) {
        val token = accessToken(url)?.first ?: return
        val messages = Channel<String>(Channel.UNLIMITED)
        val listener = object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                messages.trySend(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                messages.close(IOException(tr("Verbindung beendet", "Connection closed")))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                messages.close(t)
            }
        }
        val ws = http.newWebSocket(Request.Builder().url("$url/api/websocket").build(), listener)
        socket = ws
        withTimeout(10_000) {
            check(JSONObject(messages.receive()).optString("type") == "auth_required")
            ws.send(JSONObject().put("type", "auth").put("access_token", token).toString())
            if (JSONObject(messages.receive()).optString("type") != "auth_ok") {
                accessToken = null
                throw IOException("auth_invalid")
            }
        }
        activeUrl = url
        error = null
        connected()
        coroutineScope {
            val watcher = launch {
                snapshotFlow { withGroupMembers(store.data.entityIds, states::get) }.distinctUntilChanged().collect(::subscribe)
            }
            try {
                // Große Antworten (alle Entitäten) nicht im UI-Thread zerlegen; die Reihenfolge bleibt.
                for (text in messages) handle(withContext(Dispatchers.Default) { JSONObject(text) })
            } finally {
                watcher.cancel()
            }
        }
    }

    private fun handle(message: JSONObject) {
        val id = message.optInt("id")
        when (message.optString("type")) {
            "event" -> if (id == subscription) applyEntityEvent(states, message.getJSONObject("event"))
            "result" -> pending.remove(id)?.complete(message)
        }
    }

    private fun send(message: JSONObject): Int {
        val id = nextId++
        socket?.send(message.put("id", id).toString())
        return id
    }

    private fun subscribe(ids: Set<String>) {
        if (subscription != 0) send(JSONObject().put("type", "unsubscribe_events").put("subscription", subscription))
        subscription = 0
        states.keys.retainAll(ids)
        if (ids.isNotEmpty()) {
            subscription = send(JSONObject().put("type", "subscribe_entities").put("entity_ids", JSONArray(ids.toList())))
        }
    }

    private suspend fun request(message: JSONObject): JSONObject {
        check(activeUrl != null) { tr("Nicht verbunden", "Not connected") }
        val answer = CompletableDeferred<JSONObject>()
        pending[send(message)] = answer
        val result = withTimeout(15_000) { answer.await() }
        if (!result.optBoolean("success")) throw IOException(result.optJSONObject("error")?.optString("message") ?: tr("Fehler", "Error"))
        return result
    }

    /** Ruft einen Dienst auf; [failed] bekommt eine Meldung, wenn das nicht klappt. */
    fun call(domain: String, service: String, entity: String, data: JSONObject = JSONObject(), failed: (String) -> Unit) {
        if (activeUrl == null) return failed(tr("Keine Verbindung zu Home Assistant", "No connection to Home Assistant"))
        scope.launch {
            try {
                request(
                    JSONObject().put("type", "call_service").put("domain", domain).put("service", service)
                        .put("service_data", data)
                        .apply { if (entity.isNotEmpty()) put("target", JSONObject().put("entity_id", entity)) },
                )
            } catch (e: Exception) {
                failed("Home Assistant: ${e.message ?: tr("keine Antwort", "no response")}")
            }
        }
    }

    suspend fun entities(): List<HaChoice> {
        val result = request(JSONObject().put("type", "get_states")).getJSONArray("result")
        return (0 until result.length()).map { i ->
            val item = result.getJSONObject(i)
            val state = EntityState(item.getString("entity_id"), item.optString("state"), item.optJSONObject("attributes") ?: JSONObject())
            HaChoice(state.id, state.name, state.icon())
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }

    /** Verlauf je Entität seit [hours] Stunden. */
    suspend fun history(ids: List<String>, hours: Int): Map<String, List<HistoryPoint>> {
        val start = java.time.Instant.now().minusSeconds(hours * 3600L).toString()
        val result = request(
            JSONObject().put("type", "history/history_during_period").put("start_time", start)
                .put("entity_ids", JSONArray(ids)).put("minimal_response", true).put("no_attributes", true),
        ).getJSONObject("result")
        return ids.associateWith { parseHistory(result.optJSONArray(it)) }
    }

    /** Tagesvorhersage einer Wetter-Entität. */
    suspend fun forecast(entity: String): List<Forecast> {
        val result = request(
            JSONObject().put("type", "call_service").put("domain", "weather").put("service", "get_forecasts")
                .put("service_data", JSONObject().put("type", "daily"))
                .put("target", JSONObject().put("entity_id", entity)).put("return_response", true),
        ).getJSONObject("result")
        return parseForecast(result.optJSONObject("response")?.optJSONObject(entity)?.optJSONArray("forecast"))
    }

    /** Die gespeicherte Konfiguration eines Dashboards, z. B. „/dashboard-mobil“. */
    suspend fun dashboardConfig(path: String): JSONObject {
        val name = path.removePrefix("/")
        return request(
            JSONObject().put("type", "lovelace/config").put("url_path", if (name == "lovelace") JSONObject.NULL else name),
        ).getJSONObject("result")
    }

    suspend fun dashboards(): List<HaChoice> {
        val result = request(JSONObject().put("type", "lovelace/dashboards/list")).getJSONArray("result")
        val listed = (0 until result.length()).map { i ->
            val item = result.getJSONObject(i)
            HaChoice(
                "/" + item.getString("url_path"), item.optString("title"),
                item.optString("icon").removePrefix("mdi:").ifEmpty { "view-dashboard" },
            )
        }
        return listOf(HaChoice("/lovelace", tr("Übersicht", "Overview"), "view-dashboard")) + listed.filter { it.id != "/lovelace" }
    }

    companion object {
        /** Home Assistant verlangt nur, dass beide Adressen denselben Host haben; aufgerufen wird er nie. */
        const val CLIENT_ID = "http://halauncher.invalid/"
        const val REDIRECT = "http://halauncher.invalid/auth"
    }
}
