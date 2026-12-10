package fr.maison.reseau

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentUrlTest {
    @Test
    fun accepts_http_and_https_urls() {
        assertTrue(isValidAgentUrl("http://192.168.1.10:8765"))
        assertTrue(isValidAgentUrl("http://192.168.1.10:8765/"))
        assertTrue(isValidAgentUrl("https://agent.example.org"))
    }

    @Test
    fun rejects_missing_scheme_blank_and_garbage() {
        assertFalse(isValidAgentUrl("192.168.1.10:8765"))
        assertFalse(isValidAgentUrl(""))
        assertFalse(isValidAgentUrl("   "))
        assertFalse(isValidAgentUrl("ftp://192.168.1.10"))
        assertFalse(isValidAgentUrl("http://"))
        assertFalse(isValidAgentUrl("not a url"))
    }
}
