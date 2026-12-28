package de.halauncher

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup.LayoutParams
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

/** Was eine Seite aus dem Web an andere Apps weiterreichen darf. */
private val EXTERNAL_SCHEMES = setOf("http", "https", "mailto", "tel", "geo")

private fun sameOrigin(a: Uri, b: Uri) = a.scheme == b.scheme && a.encodedAuthority == b.encodedAuthority

/**
 * Ohne feste Größe rechnet die Seite mit einer Fensterhöhe von 0, und alles, was sich danach
 * richtet (in HA die Dialoge mit Verlauf und Details), bleibt unsichtbar.
 */
private fun WebView.fillParent() {
    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
}

/** Die Anmeldeseite von Home Assistant; fängt den Rücksprung mit dem Code ab. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(ha: HaClient, urls: List<String>, onDone: () -> Unit) {
    val colors = LocalHaColors.current
    val scope = rememberCoroutineScope()
    var index by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val state = remember { UUID.randomUUID().toString() }
    val offered = loginUrls(urls)
    val base = offered.getOrNull(index)

    Column(Modifier.fillMaxSize().imePadding()) {
        if (base == null) {
            Text(tr("Keine Adresse eingetragen.", "No address entered."), Modifier.padding(16.dp), color = colors.text)
            return@Column
        }
        error?.let { Text(it, Modifier.padding(16.dp), color = colors.accent) }
        if (offered.size > 1) {
            OutlineButton("swap-horizontal", tr("Andere Adresse versuchen (aktuell $base)", "Try another address (current: $base)")) {
                index = (index + 1) % offered.size
                error = null
            }
        }
        key(base) {
            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        fillParent()
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : WebViewClient() {
                            private var used = false

                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val url = request.url
                                if (!url.toString().startsWith(HaClient.REDIRECT)) return false
                                val code = url.getQueryParameter("code")
                                if (!used && code != null && url.getQueryParameter("state") == state) {
                                    used = true
                                    scope.launch {
                                        try {
                                            ha.signIn(base, code, urls)
                                            onDone()
                                        } catch (e: Exception) {
                                            error = tr("Anmeldung fehlgeschlagen: ${e.message}", "Sign-in failed: ${e.message}")
                                        }
                                    }
                                }
                                return true
                            }
                        }
                        loadUrl(ha.loginUrl(base, state))
                    }
                },
                onRelease = { it.destroy() },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Brücke, über die die HA-Oberfläche ihr Token von der App bekommt („external auth“). */
private class AuthBridge(private val view: WebView, private val base: String, private val ha: HaClient, private val scope: CoroutineScope) {
    @JavascriptInterface
    fun getExternalAuth(payload: String) {
        if (runCatching { JSONObject(payload).getString("callback") }.getOrNull() != "externalAuthSetToken") return
        view.post {
            // Nur die eigene Instanz bekommt ein Token.
            if (!sameOrigin(Uri.parse(view.url ?: return@post), Uri.parse(base))) return@post
            scope.launch {
                val token = runCatching { ha.accessToken(base) }.getOrNull()
                val script = if (token == null) "window.externalAuthSetToken(false)" else {
                    val data = JSONObject().put("access_token", token.first).put("expires_in", token.second)
                    "window.externalAuthSetToken(true, $data)"
                }
                view.evaluateJavascript(script, null)
            }
        }
    }

    /** Abmelden geht nur in den Einstellungen des Launchers. */
    @JavascriptInterface
    fun revokeExternalAuth(payload: String) {
        view.post { view.evaluateJavascript("window.externalAuthRevokeToken(false)", null) }
    }
}

/** Eine Seite aus Home Assistant, samt Custom Cards. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HaWebPage(ha: HaClient, path: String, reload: Int, onSetup: () -> Unit) {
    val colors = LocalHaColors.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val base = ha.activeUrl
    // Bricht die Verbindung kurz ab, bleibt die geladene Seite stehen.
    var shownBase by remember(path) { mutableStateOf(base) }
    if (base != null && base != shownBase) shownBase = base
    val url = shownBase

    if (url == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(Modifier.padding(24.dp)) {
                Text(ha.error ?: if (ha.signedIn) tr("Verbindung wird aufgebaut …", "Connecting …") else tr("Nicht bei Home Assistant angemeldet.", "Not signed in to Home Assistant."), color = colors.text)
                OutlineButton("cog", tr("Zu den Einstellungen", "Go to settings"), onSetup)
            }
        }
        return
    }

    var web by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    BackHandler(enabled = canGoBack) { web?.goBack() }

    key(url, path, reload) {
        AndroidView(
            factory = {
                WebView(it).apply {
                    fillParent()
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    addJavascriptInterface(AuthBridge(this, url, ha, scope), "externalApp")
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (sameOrigin(request.url, Uri.parse(url))) return false
                            // Fremde Seiten im Browser öffnen. Andere Adressarten erreichen keine Apps.
                            if (request.url.scheme in EXTERNAL_SCHEMES) runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, request.url).addCategory(Intent.CATEGORY_BROWSABLE))
                            }
                            return true
                        }

                        override fun doUpdateVisitedHistory(view: WebView, visited: String, isReload: Boolean) {
                            canGoBack = view.canGoBack()
                        }
                    }
                    loadUrl(Uri.parse(url + path).buildUpon().appendQueryParameter("external_auth", "1").build().toString())
                    web = this
                }
            },
            onRelease = { it.destroy() },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
