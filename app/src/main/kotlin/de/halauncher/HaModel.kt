package de.halauncher

import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Zustand einer Entität, wie ihn Home Assistant liefert. */
data class EntityState(val id: String, val state: String, val attributes: JSONObject) {
    val domain get() = id.substringBefore('.')
    val name: String get() = attributes.optString("friendly_name").ifEmpty { id }
    val deviceClass: String get() = attributes.optString("device_class")
    val available get() = state != "unavailable" && state != "unknown"

    val active get() = available && when (domain) {
        "light", "switch", "fan", "input_boolean", "schedule", "binary_sensor", "automation", "script", "humidifier", "siren", "remote" -> state == "on"
        "cover", "valve" -> state != "closed"
        "lock" -> state != "locked"
        "person", "device_tracker" -> state == "home"
        "climate", "water_heater" -> state != "off"
        "media_player" -> state !in listOf("off", "idle", "standby")
        "vacuum", "lawn_mower" -> state in listOf("cleaning", "mowing", "returning")
        "alarm_control_panel" -> state != "disarmed"
        else -> false
    }

    /** Der Dienst, den ein Tippen auf das Symbol auslöst, oder null. */
    fun toggle(): Pair<String, String>? {
        if (!available) return null
        return when (domain) {
            "light", "switch", "fan", "input_boolean", "automation", "humidifier", "siren", "remote", "media_player" ->
                domain to if (domain == "media_player") "media_play_pause" else "toggle"
            // Tore und Schlösser öffnen nie durch ein einzelnes Tippen auf die Karte.
            "cover" -> if (deviceClass in listOf("garage", "gate", "door")) null else "cover" to "toggle"
            "valve" -> "valve" to "toggle"
            "script", "scene" -> domain to "turn_on"
            "button", "input_button" -> domain to "press"
            else -> null
        }
    }

    /** MDI-Name ohne „mdi:“. */
    fun icon(): String {
        attributes.optString("icon").removePrefix("mdi:").let { if (it.isNotEmpty()) return it }
        return when (domain) {
            "light" -> "lightbulb"
            "switch" -> if (deviceClass == "outlet") "power-plug" else "toggle-switch-variant"
            "fan" -> "fan"
            "cover" -> when (deviceClass) {
                "garage" -> if (active) "garage-open" else "garage"
                "door", "gate" -> "gate"
                "window" -> if (active) "window-open" else "window-closed"
                else -> if (active) "window-shutter-open" else "window-shutter"
            }
            "lock" -> if (active) "lock-open-variant" else "lock"
            "climate" -> "thermostat"
            "media_player" -> "cast"
            "person" -> "account"
            "schedule" -> "calendar-clock"
            "input_boolean" -> if (active) "toggle-switch-variant" else "toggle-switch-variant-off"
            "number", "input_number" -> "ray-vertex"
            "select", "input_select" -> "format-list-bulleted"
            "update" -> "package-up"
            "timer" -> "timer-outline"
            "counter" -> "counter"
            "device_tracker" -> "crosshairs-gps"
            "scene" -> "palette"
            "script" -> "script-text"
            "automation" -> "robot"
            "button", "input_button" -> "gesture-tap-button"
            "weather" -> "weather-partly-cloudy"
            "sun" -> "white-balance-sunny"
            "camera" -> "video"
            "vacuum" -> "robot-vacuum"
            "todo" -> "clipboard-list"
            "binary_sensor" -> when (deviceClass) {
                "door" -> if (active) "door-open" else "door-closed"
                "window" -> if (active) "window-open" else "window-closed"
                "motion", "occupancy" -> "motion-sensor"
                "moisture" -> "water-alert"
                "smoke" -> "smoke-detector"
                else -> if (active) "checkbox-marked-circle" else "radiobox-blank"
            }
            "sensor" -> when (deviceClass) {
                "temperature" -> "thermometer"
                "humidity" -> "water-percent"
                "power" -> "flash"
                "energy" -> "lightning-bolt"
                "battery" -> "battery"
                "illuminance" -> "brightness-5"
                else -> "eye"
            }
            else -> "bookmark"
        }
    }

    /** Zustand zum Anzeigen, in der Sprache des Geräts und mit Einheit. */
    fun display(locale: Locale = Locale.getDefault()): String {
        val unit = attributes.optString("unit_of_measurement")
        if (deviceClass == "timestamp" || domain in listOf("scene", "button", "input_button")) {
            // Zeitpunkte in Ortszeit; bei Szenen und Tastern sagt der letzte Aufruf nichts.
            if (domain != "sensor") return if (available) "" else if (state == "unknown") tr("Unbekannt", "Unknown") else tr("Nicht verfügbar", "Unavailable")
            runCatching {
                return OffsetDateTime.parse(state).atZoneSameInstant(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale))
            }
        }
        state.toDoubleOrNull()?.let { number ->
            val decimals = state.substringAfter('.', "").length.coerceAtMost(2)
            val text = String.format(locale, "%.${decimals}f", number)
            return if (unit.isEmpty()) text else "$text $unit"
        }
        return when (state) {
            "on" -> if (deviceClass in listOf("door", "window", "garage_door", "opening")) tr("Offen", "Open") else if (domain == "binary_sensor" && deviceClass in listOf("motion", "occupancy")) tr("Erkannt", "Detected") else tr("Ein", "On")
            "off" -> if (deviceClass in listOf("door", "window", "garage_door", "opening")) tr("Geschlossen", "Closed") else if (domain == "binary_sensor" && deviceClass in listOf("motion", "occupancy")) tr("Frei", "Clear") else tr("Aus", "Off")
            "open" -> tr("Offen", "Open")
            "opening" -> tr("Öffnet", "Opening")
            "closed" -> tr("Geschlossen", "Closed")
            "closing" -> tr("Schließt", "Closing")
            "locked" -> tr("Verriegelt", "Locked")
            "unlocked" -> tr("Entriegelt", "Unlocked")
            "home" -> tr("Zuhause", "Home")
            "not_home" -> tr("Abwesend", "Away")
            "playing" -> tr("Wiedergabe", "Playing")
            "paused" -> tr("Pausiert", "Paused")
            "idle" -> tr("Bereit", "Idle")
            "standby" -> "Standby"
            "heat" -> tr("Heizen", "Heating")
            "cool" -> tr("Kühlen", "Cooling")
            "auto" -> tr("Automatik", "Auto")
            "unavailable" -> tr("Nicht verfügbar", "Unavailable")
            "unknown" -> tr("Unbekannt", "Unknown")
            else -> if (domain in listOf("scene", "button", "input_button")) "" else state
        }
    }
}

/**
 * Wendet ein Ereignis von `subscribe_entities` an: „a“ neue Zustände, „c“ Änderungen, „r“ entfernt.
 */
fun applyEntityEvent(states: MutableMap<String, EntityState>, event: JSONObject) {
    event.optJSONObject("a")?.let { added ->
        added.keys().forEach { id ->
            val data = added.getJSONObject(id)
            states[id] = EntityState(id, data.optString("s"), data.optJSONObject("a") ?: JSONObject())
        }
    }
    event.optJSONObject("c")?.let { changed ->
        changed.keys().forEach loop@{ id ->
            val old = states[id] ?: return@loop
            val change = changed.getJSONObject(id)
            val plus = change.optJSONObject("+")
            val attributes = JSONObject(old.attributes.toString())
            plus?.optJSONObject("a")?.let { new -> new.keys().forEach { attributes.put(it, new.get(it)) } }
            change.optJSONObject("-")?.optJSONArray("a")?.let { gone ->
                for (i in 0 until gone.length()) attributes.remove(gone.getString(i))
            }
            val state = if (plus != null && plus.has("s")) plus.getString("s") else old.state
            states[id] = EntityState(id, state, attributes)
        }
    }
    event.optJSONArray("r")?.let { removed ->
        for (i in 0 until removed.length()) states.remove(removed.getString(i))
    }
}

/** Ein Punkt im Verlauf; [time] in Sekunden seit 1970. */
data class HistoryPoint(val time: Double, val state: String)

/** Antwort von `history/history_during_period` in ihrer Kurzform: „s“ Zustand, „lu“ Zeitpunkt. */
fun parseHistory(items: JSONArray?): List<HistoryPoint> = (0 until (items?.length() ?: 0)).mapNotNull { i ->
    val item = items!!.getJSONObject(i)
    val time = item.optDouble("lu", item.optDouble("lc"))
    if (time.isNaN()) null else HistoryPoint(time, item.optString("s"))
}

data class Forecast(val time: String, val condition: String, val high: Double?, val low: Double?)

fun parseForecast(items: JSONArray?): List<Forecast> = (0 until (items?.length() ?: 0)).map { i ->
    val item = items!!.getJSONObject(i)
    Forecast(
        item.optString("datetime"), item.optString("condition"),
        item.optDouble("temperature").takeUnless { it.isNaN() }, item.optDouble("templow").takeUnless { it.isNaN() },
    )
}

fun weatherIcon(condition: String) = when (condition) {
    "clear-night" -> "weather-night"
    "cloudy" -> "weather-cloudy"
    "fog" -> "weather-fog"
    "hail" -> "weather-hail"
    "lightning" -> "weather-lightning"
    "lightning-rainy" -> "weather-lightning-rainy"
    "partlycloudy" -> "weather-partly-cloudy"
    "pouring" -> "weather-pouring"
    "rainy" -> "weather-rainy"
    "snowy" -> "weather-snowy"
    "snowy-rainy" -> "weather-snowy-rainy"
    "sunny" -> "weather-sunny"
    "windy", "windy-variant" -> "weather-windy"
    else -> "alert-circle-outline"
}

fun weatherText(condition: String) = when (condition) {
    "clear-night" -> tr("Klare Nacht", "Clear night")
    "cloudy" -> tr("Bewölkt", "Cloudy")
    "fog" -> tr("Nebel", "Fog")
    "hail" -> tr("Hagel", "Hail")
    "lightning" -> tr("Gewitter", "Lightning")
    "lightning-rainy" -> tr("Gewitterregen", "Thunderstorms")
    "partlycloudy" -> tr("Teils bewölkt", "Partly cloudy")
    "pouring" -> tr("Starkregen", "Pouring")
    "rainy" -> tr("Regen", "Rainy")
    "snowy" -> tr("Schnee", "Snowy")
    "snowy-rainy" -> tr("Schneeregen", "Sleet")
    "sunny" -> tr("Sonnig", "Sunny")
    "windy", "windy-variant" -> tr("Windig", "Windy")
    else -> condition
}

/** Kurze Zahl für die Messanzeige: höchstens eine Nachkommastelle, große Werte ohne. */
fun gaugeNumber(value: Double, locale: Locale = Locale.getDefault()): String {
    val decimals = if (kotlin.math.abs(value) >= 100 || value == kotlin.math.floor(value)) 0 else 1
    val text = String.format(locale, "%.${decimals}f", value)
    // „-20,0“ nach dem Runden zu „-20“ kürzen.
    return if (decimals == 1 && text.endsWith('0')) text.dropLast(2) else text
}
