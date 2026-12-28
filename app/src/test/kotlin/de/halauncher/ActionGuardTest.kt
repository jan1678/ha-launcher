package de.halauncher

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionGuardTest {
    private fun cover(id: String, deviceClass: String? = null, vararg members: String) = EntityState(
        id, "closed",
        JSONObject().apply {
            deviceClass?.let { put("device_class", it) }
            if (members.isNotEmpty()) put("entity_id", JSONArray(members.toList()))
        },
    )

    private val states = listOf(
        cover("cover.rollo", "shutter"),
        cover("cover.garage", "garage"),
        cover("cover.alle", null, "cover.rollo", "cover.garage"),
        cover("cover.rollos", null, "cover.rollo"),
    ).associateBy { it.id }

    private fun asks(service: String, target: String? = null, data: Map<String, Any> = emptyMap()) =
        needsConfirmation(service, actionTargets(HaAction(ActionKind.PERFORM, service, target, data)), states::get)

    @Test
    fun `Ziele in den Dienstdaten zaehlen mit`() {
        assertTrue(asks("cover.open_cover", data = mapOf("entity_id" to "cover.garage")))
        assertTrue(asks("cover.open_cover", "cover.rollo", mapOf("entity_id" to listOf("cover.garage"))))
        assertTrue(asks("cover.open_cover", data = mapOf("entity_id" to "cover.rollo, Cover.Garage")))
        assertTrue(asks("homeassistant.turn_on", data = mapOf("entity_id" to "lock.haustuer")))
        assertTrue(asks("scene.apply", data = mapOf("entities" to mapOf("lock.haustuer" to "unlocked"))))
    }

    @Test
    fun `ohne eindeutiges Ziel wird gefragt`() {
        assertTrue(asks("lock.unlock"))
        assertTrue(asks("alarm_control_panel.alarm_disarm", data = mapOf("area_id" to "flur")))
        assertTrue(asks("cover.open_cover"))
        assertTrue(asks("cover.open_cover", data = mapOf("area_id" to "hof")))
        assertTrue(asks("cover.open_cover", "cover.rollo", mapOf("device_id" to "abc")))
        assertTrue(asks("cover.open_cover", data = mapOf("entity_id" to "all")))
        assertTrue(asks("cover.open_cover", "cover.unbekannt"))
        assertTrue(asks("homeassistant.turn_on", data = mapOf("entity_id" to "0123456789abcdef")))
    }

    @Test
    fun `Gruppen mit einem Tor fragen nach`() {
        assertTrue(asks("cover.open_cover", "cover.alle"))
        assertFalse(asks("cover.open_cover", "cover.rollos"))
    }

    @Test
    fun `Antippen bewegt keine Gruppe mit Tor`() {
        assertNull(tapToggle(states["cover.alle"], states::get))
        assertNotNull(tapToggle(states["cover.rollos"], states::get))
        assertNotNull(tapToggle(states["cover.rollo"], states::get))
    }

    @Test
    fun `Mitglieder von Gruppen werden mit abonniert`() {
        assertEquals(setOf("cover.alle", "cover.rollo", "cover.garage"), withGroupMembers(setOf("cover.alle"), states::get))
    }

    @Test
    fun `Harmloses laeuft ohne Rueckfrage`() {
        assertFalse(asks("cover.close_cover", "cover.rollo"))
        assertFalse(asks("light.turn_on", data = mapOf("area_id" to "flur")))
        assertFalse(asks("script.turn_on", "script.gute_nacht"))
        assertFalse(asks("homeassistant.toggle", "light.decke"))
    }
}
