package de.halauncher

/** Eine Aktion, die sich einem Aktionsknopf zuweisen lässt. Ohne [icon] zeigt der Knopf das Symbol der Entität. */
data class ActionChoice(val service: String, val label: String, val icon: String? = null)

val ACTION_DOMAINS = listOf(
    "script", "scene", "automation", "button", "input_button", "light", "switch", "input_boolean", "fan", "cover", "valve",
    "lock", "media_player", "vacuum", "humidifier", "siren", "remote", "climate",
    "counter", "timer", "input_number", "input_select", "select",
)

/** Die Aktionen, die zu einer Entität dieser Art passen; die naheliegende steht vorn. */
fun actionChoices(domain: String): List<ActionChoice> {
    fun choice(service: String, de: String, en: String, icon: String? = null) = ActionChoice("$domain.$service", tr(de, en), icon)
    val toggle = choice("toggle", "Umschalten", "Toggle")
    val on = choice("turn_on", "Einschalten", "Turn on", "power-on")
    val off = choice("turn_off", "Ausschalten", "Turn off", "power-off")
    return when (domain) {
        "script" -> listOf(choice("turn_on", "Ausführen", "Run"), choice("turn_off", "Abbrechen", "Cancel", "stop"))
        "scene" -> listOf(choice("turn_on", "Aktivieren", "Activate"))
        "button", "input_button" -> listOf(choice("press", "Drücken", "Press"))
        "automation" -> listOf(choice("trigger", "Auslösen", "Trigger"), toggle, on, off)
        "light", "switch", "input_boolean", "fan", "humidifier", "siren", "remote" -> listOf(toggle, on, off)
        "cover" -> listOf(
            toggle,
            choice("open_cover", "Öffnen", "Open", "arrow-up"),
            choice("close_cover", "Schließen", "Close", "arrow-down"),
            choice("stop_cover", "Anhalten", "Stop", "stop"),
        )
        "valve" -> listOf(toggle, choice("open_valve", "Öffnen", "Open", "valve-open"), choice("close_valve", "Schließen", "Close", "valve-closed"))
        "lock" -> listOf(choice("lock", "Verriegeln", "Lock", "lock"), choice("unlock", "Entriegeln", "Unlock", "lock-open"))
        "media_player" -> listOf(
            choice("media_play_pause", "Wiedergabe/Pause", "Play/pause", "play-pause"),
            choice("media_next_track", "Nächster Titel", "Next track", "skip-next"),
            choice("volume_up", "Lauter", "Volume up", "volume-plus"),
            choice("volume_down", "Leiser", "Volume down", "volume-minus"),
            on,
            off,
        )
        "vacuum" -> listOf(
            choice("start", "Starten", "Start", "play"),
            choice("pause", "Pause", "Pause", "pause"),
            choice("return_to_base", "Zur Station", "Return to base", "home-import-outline"),
        )
        "climate" -> listOf(on, off)
        "counter" -> listOf(
            choice("reset", "Zurücksetzen", "Reset", "restore"),
            choice("increment", "Hochzählen", "Increment", "plus"),
            choice("decrement", "Herunterzählen", "Decrement", "minus"),
        )
        "timer" -> listOf(
            choice("start", "Starten", "Start", "play"),
            choice("pause", "Pause", "Pause", "pause"),
            choice("cancel", "Abbrechen", "Cancel", "stop"),
            choice("finish", "Beenden", "Finish", "check"),
        )
        "input_number" -> listOf(choice("increment", "Erhöhen", "Increase", "plus"), choice("decrement", "Verringern", "Decrease", "minus"))
        "input_select", "select" -> listOf(
            choice("select_next", "Nächste Option", "Next option", "skip-next"),
            choice("select_previous", "Vorherige Option", "Previous option", "skip-previous"),
        )
        else -> emptyList()
    }
}
