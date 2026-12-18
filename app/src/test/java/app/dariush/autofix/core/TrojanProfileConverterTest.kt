package app.dariush.autofix.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class TrojanProfileConverterTest {
    @Test fun convertsTlsWebSocket() {
        val result = TrojanProfileConverter.convert("trojan://secret%40pass@example.test:443?security=tls&type=ws&sni=cdn.example.test&host=cdn.example.test&path=%2Fedge")
        assertTrue(result.safeMessage, result.success)
        val outbound = JSONObject(result.config!!).getJSONArray("outbounds").getJSONObject(0)
        assertEquals("trojan", outbound.getString("type"))
        assertEquals("secret@pass", outbound.getString("password"))
        assertEquals("cdn.example.test", outbound.getJSONObject("tls").getString("server_name"))
        assertEquals("/edge", outbound.getJSONObject("transport").getString("path"))
    }
    @Test fun rejectsPlaintextAndMalformed() {
        assertFalse(TrojanProfileConverter.convert("trojan://pw@example.test:443?security=none").success)
        assertFalse(TrojanProfileConverter.convert("trojan://@example.test:443").success)
    }
}
