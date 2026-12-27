package de.halauncher

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HaModelTest {
    @Test
    fun compressedEventsAddChangeAndRemove() {
        val states = HashMap<String, EntityState>()
        applyEntityEvent(states, JSONObject("""{"a":{"light.a":{"s":"off","a":{"friendly_name":"A","x":1}}}}"""))
        applyEntityEvent(states, JSONObject("""{"c":{"light.a":{"+":{"s":"on","a":{"brightness":128}},"-":{"a":["x"]}}}}"""))
        val light = states.getValue("light.a")
        assertEquals("on", light.state)
        assertEquals("A", light.name)
        assertEquals(128, light.attributes.getInt("brightness"))
        assertEquals(false, light.attributes.has("x"))
        applyEntityEvent(states, JSONObject("""{"r":["light.a"]}"""))
        assertEquals(0, states.size)
    }

    @Test
    fun locksAndGaragesNeverToggleFromTheCard() {
        assertNull(EntityState("lock.tuer", "locked", JSONObject()).toggle())
        assertNull(EntityState("cover.tor", "closed", JSONObject("""{"device_class":"garage"}""")).toggle())
        assertNull(EntityState("light.a", "unavailable", JSONObject()).toggle())
        assertEquals("light" to "toggle", EntityState("light.a", "off", JSONObject()).toggle())
    }

    @Test
    fun numbersAreShownWithUnit() {
        val sensor = EntityState("sensor.t", "21.456", JSONObject("""{"unit_of_measurement":"°C"}"""))
        assertEquals("21,46 °C", sensor.display())
    }
}
