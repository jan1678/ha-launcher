package de.halauncher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/** Auswahl einer Entität oder eines Dashboards, direkt aus Home Assistant geladen. */
@Composable
fun HaPicker(placeholder: String, load: suspend () -> List<HaChoice>, onPick: (HaChoice) -> Unit) {
    val colors = LocalHaColors.current
    var all by remember { mutableStateOf<List<HaChoice>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        try {
            all = load()
        } catch (e: IllegalStateException) {
            error = tr("Keine Verbindung zu Home Assistant. Melde dich in den Einstellungen an.", "No connection to Home Assistant. Sign in in the settings.")
        } catch (e: java.io.IOException) {
            error = "Home Assistant: ${e.message}"
        }
    }
    val words = query.trim().split(' ')
    val shown = all.orEmpty().filter { choice -> words.all { choice.title.contains(it, true) || choice.id.contains(it, true) } }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text(placeholder) }, singleLine = true, shape = CardShape,
        )
        Text(error ?: if (all == null) tr("Wird geladen …", "Loading …") else "", color = colors.secondaryText, modifier = Modifier.padding(8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.id }) { choice ->
                Row(Modifier.fillMaxWidth().clickable { onPick(choice) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MdiIcon(choice.icon, tint = colors.secondaryText)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(choice.title, color = colors.text)
                        Text(choice.id, color = colors.secondaryText, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** Regler, der erst beim Loslassen sendet. */
@Composable
private fun ValueSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onSet: (Float) -> Unit) {
    var position by remember(value) { mutableFloatStateOf(value.coerceIn(range)) }
    Column(Modifier.padding(horizontal = 24.dp)) {
        Text("$label: ${position.toInt()}", color = LocalHaColors.current.secondaryText)
        Slider(position, { position = it }, valueRange = range, onValueChangeFinished = { onSet(position) })
    }
}

/** Details und Bedienung einer Entität, angelehnt an den „Mehr Info“-Dialog. */
@Composable
fun EntityDetail(ha: HaClient, entity: String, failed: (String) -> Unit) {
    val state = ha.states[entity]
    val colors = LocalHaColors.current
    if (state == null) {
        SheetMenu(entity) { Text(tr("Kein Zustand verfügbar.", "No state available."), Modifier.padding(24.dp), color = colors.secondaryText) }
        return
    }
    val attributes = state.attributes
    fun call(service: String, data: JSONObject = JSONObject(), domain: String = state.domain) =
        ha.call(domain, service, state.id, data, failed)

    @Composable
    fun action(icon: String, label: String, service: String, data: JSONObject = JSONObject()) =
        SheetAction(icon, label) { call(service, data) }

    SheetMenu(state.name) {
        Text(state.display(), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 28.sp, color = colors.text)
        // Szenen und Taster haben keinen Zustand, dessen Verlauf etwas sagt.
        val hasHistory = state.domain !in listOf("scene", "button", "input_button")
        var hours by remember { mutableIntStateOf(24) }
        if (hasHistory) Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(24 to tr("24 Stunden", "24 hours"), 168 to tr("7 Tage", "7 days")).forEach { (value, label) ->
                FilterChip(hours == value, { hours = value }, { Text(label) })
            }
        }
        if (hasHistory) HistoryGraph(ha, listOf(EntityRow(entity)), hours, Modifier.fillMaxWidth().height(if (state.state.toDoubleOrNull() != null) 180.dp else 72.dp).padding(horizontal = 24.dp))
        if (!state.available) return@SheetMenu
        when (state.domain) {
            "light" -> {
                action("power", "Ein-/Ausschalten", "toggle")
                if (attributes.optJSONArray("supported_color_modes")?.toString() != "[\"onoff\"]") {
                    ValueSlider(tr("Helligkeit in %", "Brightness in %"), attributes.optDouble("brightness", 0.0).toFloat() / 2.55f, 1f..100f) {
                        call("turn_on", JSONObject().put("brightness_pct", it.toInt()))
                    }
                }
            }
            "cover" -> {
                action("arrow-up", tr("Öffnen", "Open"), "open_cover")
                action("stop", tr("Anhalten", "Stop"), "stop_cover")
                action("arrow-down", tr("Schließen", "Close"), "close_cover")
                if (attributes.has("current_position")) {
                    ValueSlider("Position in %", attributes.optInt("current_position").toFloat(), 0f..100f) {
                        call("set_cover_position", JSONObject().put("position", it.toInt()))
                    }
                }
            }
            "climate" -> {
                val target = attributes.optDouble("temperature")
                val step = attributes.optDouble("target_temp_step", 0.5)
                attributes.opt("current_temperature")?.let {
                    Text(tr("Gemessen: $it °", "Measured: $it °"), Modifier.padding(horizontal = 24.dp), color = colors.secondaryText)
                }
                if (!target.isNaN()) {
                    action("plus", tr("Wärmer (${target + step} °)", "Warmer (${target + step} °)"), "set_temperature", JSONObject().put("temperature", target + step))
                    action("minus", tr("Kühler (${target - step} °)", "Cooler (${target - step} °)"), "set_temperature", JSONObject().put("temperature", target - step))
                }
                val modes = attributes.optJSONArray("hvac_modes")
                for (i in 0 until (modes?.length() ?: 0)) {
                    val mode = modes!!.getString(i)
                    action(if (mode == state.state) "radiobox-marked" else "radiobox-blank", tr("Modus: $mode", "Mode: $mode"), "set_hvac_mode", JSONObject().put("hvac_mode", mode))
                }
            }
            "media_player" -> {
                action("play-pause", "Wiedergabe/Pause", "media_play_pause")
                action("skip-previous", tr("Zurück", "Previous"), "media_previous_track")
                action("skip-next", tr("Weiter", "Next"), "media_next_track")
                action("power", "Ein-/Ausschalten", "toggle")
                if (attributes.has("volume_level")) {
                    ValueSlider(tr("Lautstärke in %", "Volume in %"), attributes.optDouble("volume_level").toFloat() * 100, 0f..100f) {
                        call("volume_set", JSONObject().put("volume_level", it / 100.0))
                    }
                }
            }
            // Schlösser nur hier und mit eindeutiger Aktion; ein Code wird nicht unterstützt.
            "lock" -> {
                action("lock", tr("Verriegeln", "Lock"), "lock")
                action("lock-open-variant", tr("Entriegeln", "Unlock"), "unlock")
            }
            "number", "input_number" -> {
                val min = attributes.optDouble("min", 0.0).toFloat()
                val max = attributes.optDouble("max", 100.0).toFloat()
                if (max > min) ValueSlider(tr("Wert", "Value"), state.state.toFloatOrNull() ?: min, min..max) {
                    call("set_value", JSONObject().put("value", it.toInt()))
                }
            }
            "select", "input_select" -> {
                val options = attributes.optJSONArray("options")
                for (i in 0 until (options?.length() ?: 0)) {
                    val option = options!!.getString(i)
                    action(if (option == state.state) "radiobox-marked" else "radiobox-blank", option, "select_option", JSONObject().put("option", option))
                }
            }
            else -> state.toggle()?.let { (domain, service) ->
                SheetAction("power", tr("Ausführen / schalten", "Run / toggle")) { call(service, domain = domain) }
            }
        }
        Text(entity, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = colors.secondaryText, fontSize = 12.sp)
    }
}
