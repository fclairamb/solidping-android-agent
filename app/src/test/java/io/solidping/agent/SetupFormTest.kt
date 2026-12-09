package io.solidping.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupFormTest {
    @Test
    fun `once enrolled, no input is shown`() {
        for (customServer in listOf(false, true)) {
            for (customName in listOf(false, true)) {
                val form = SetupForm.of(enrolled = true, customServer = customServer, customName = customName)
                assertEquals(SetupForm(false, false, false, false, false), form)
            }
        }
    }

    @Test
    fun `before enrollment, the token and both options are shown`() {
        val form = SetupForm.of(enrolled = false, customServer = false, customName = false)
        assertTrue(form.token)
        assertTrue(form.customServerSwitch)
        assertTrue(form.customNameSwitch)
        // Default path: nothing to type besides the token.
        assertFalse(form.serverUrl)
        assertFalse(form.agentName)
    }

    @Test
    fun `each option reveals its own field`() {
        val server = SetupForm.of(enrolled = false, customServer = true, customName = false)
        assertTrue(server.serverUrl)
        assertFalse(server.agentName)
        val name = SetupForm.of(enrolled = false, customServer = false, customName = true)
        assertFalse(name.serverUrl)
        assertTrue(name.agentName)
    }

    @Test
    fun `options off mean the defaults`() {
        assertEquals("https://solidping.io", SetupForm.serverUrl(false, "https://acme.example"))
        assertEquals("https://solidping.io", SetupForm.serverUrl(true, "  "))
        assertEquals("https://acme.example", SetupForm.serverUrl(true, " https://acme.example "))
        assertNull(SetupForm.agentName(false, "Office phone"))
        assertNull(SetupForm.agentName(true, ""))
        assertEquals("Office phone", SetupForm.agentName(true, " Office phone "))
    }
}
