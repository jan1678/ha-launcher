package de.halauncher

/**
 * Was eine Aktion aus der Konfiguration tatsächlich anspricht. Home Assistant nimmt Ziele nicht nur
 * aus „target“, sondern auch aus den Dienstdaten; beide müssen in die Rückfrage einfließen.
 *
 * [entities] sind einzeln benannte Ziele, [indirect] solche, die sich hier nicht auflösen lassen
 * (Bereich, Gerät, Etage, Label).
 */
data class ActionTargets(val entities: List<String>, val indirect: List<String>)

private val INDIRECT_KEYS = listOf("device_id", "area_id", "floor_id", "label_id")
private val ENTITY_ID = Regex("[a-z0-9_]+\\.[a-z0-9_]+")

private fun ids(value: Any?): List<String> = when (value) {
    null -> emptyList()
    is Iterable<*> -> value.flatMap(::ids)
    // Home Assistant trennt an Kommas und nimmt Großschreibung an.
    else -> value.toString().split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
}

fun actionTargets(action: HaAction): ActionTargets = ActionTargets(
    // „entities“ ist die Schreibweise von scene.apply: die Entitäten samt gewünschtem Zustand.
    (ids(action.target) + ids(action.data["entity_id"]) +
        ids((action.data["entities"] as? Map<*, *>)?.keys ?: action.data["entities"])).distinct(),
    INDIRECT_KEYS.flatMap { key -> ids(action.data[key]).map { "$key: $it" } },
)

/** Schloss, Alarmanlage oder Tor, auch als Mitglied einer Gruppe. Ein unbekanntes Rollo zählt mit. */
fun isSensitive(id: String, state: (String) -> EntityState?, seen: MutableSet<String> = mutableSetOf()): Boolean {
    val domain = id.substringBefore('.')
    if (domain == "lock" || domain == "alarm_control_panel") return true
    if (domain != "cover" && domain != "group" || !seen.add(id)) return false
    val current = state(id) ?: return true
    val members = current.attributes.optJSONArray("entity_id")
    if (members != null && (0 until members.length()).any { isSensitive(members.getString(it).lowercase(), state, seen) }) return true
    return domain == "cover" && current.deviceClass in listOf("garage", "gate", "door")
}

/**
 * Der Dienst, den ein bloßes Antippen auslösen darf, oder null. Anders als [EntityState.toggle]
 * auch dann null, wenn eine Rollo-Gruppe ein Tor enthält.
 */
fun tapToggle(current: EntityState?, state: (String) -> EntityState?): Pair<String, String>? =
    current?.toggle()?.takeUnless { it.first == "cover" && isSensitive(current.id, state) }

/**
 * [ids] samt den Mitgliedern von Rollo-Gruppen: Erst ihre Art zeigt, ob eine Gruppe ein Tor
 * enthält, also werden auch ihre Zustände gebraucht.
 */
fun withGroupMembers(ids: Set<String>, state: (String) -> EntityState?): Set<String> {
    val all = HashSet<String>()
    fun add(id: String) {
        if (!all.add(id)) return
        val domain = id.substringBefore('.')
        if (domain != "cover" && domain != "group") return
        val members = state(id)?.attributes?.optJSONArray("entity_id") ?: return
        for (i in 0 until members.length()) add(members.getString(i).lowercase())
    }
    ids.forEach(::add)
    return all
}

/** Ob vor [service] nachgefragt werden muss, auch ohne „confirmation“ in der Konfiguration. */
fun needsConfirmation(service: String, targets: ActionTargets, state: (String) -> EntityState?): Boolean {
    val domain = service.substringBefore('.').lowercase()
    if (domain == "lock" || domain == "alarm_control_panel") return true
    val seen = mutableSetOf<String>()
    if (targets.entities.any { isSensitive(it, state, seen) }) return true
    // Diese Dienste können Tore bewegen: Ohne eindeutig benanntes Ziel wird immer gefragt.
    if (domain != "cover" && domain != "homeassistant") return false
    return targets.entities.isEmpty() || targets.indirect.isNotEmpty() || targets.entities.any { !ENTITY_ID.matches(it) }
}
