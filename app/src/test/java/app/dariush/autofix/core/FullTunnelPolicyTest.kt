package app.dariush.autofix.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FullTunnelPolicyTest {
    @Test
    fun forcesIpv4AndIpv6DefaultRoutesAndRemovesSplitTunnelFilters() {
        val input = """
            {
              "inbounds": [{
                "type": "tun",
                "auto_route": false,
                "route_address": ["10.0.0.0/8"],
                "route_exclude_address": ["192.168.0.0/16"],
                "include_package": ["com.example.allowed"],
                "exclude_package": ["com.example.excluded"]
              }]
            }
        """.trimIndent()

        val result = FullTunnelPolicy.apply(input)
        assertTrue(result.applied)
        val tun = JSONObject(result.config!!).getJSONArray("inbounds").getJSONObject(0)
        assertTrue(tun.getBoolean("auto_route"))
        assertTrue(tun.getBoolean("strict_route"))
        assertEquals(
            listOf("0.0.0.0/0", "::/0"),
            (0 until tun.getJSONArray("route_address").length()).map {
                tun.getJSONArray("route_address").getString(it)
            }
        )
        assertFalse(tun.has("route_exclude_address"))
        assertFalse(tun.has("route_exclude_address_set"))
        assertEquals(0, tun.getJSONArray("include_package").length())
        assertEquals(0, tun.getJSONArray("exclude_package").length())
        assertTrue(result.safeMessage.contains("not been started"))
    }

    @Test
    fun rejectsConfigWithoutTunInbound() {
        val result = FullTunnelPolicy.apply("""{"inbounds":[{"type":"mixed","listen_port":2080}]}""")
        assertFalse(result.applied)
        assertTrue(result.config == null)
    }

    @Test
    fun rejectsAmbiguousMultipleTunInbounds() {
        val result = FullTunnelPolicy.apply(
            """{"inbounds":[{"type":"tun"},{"type":"tun"}]}"""
        )
        assertFalse(result.applied)
        assertTrue(result.config == null)
    }

    @Test
    fun rejectsMalformedJsonWithoutExposingInput() {
        val result = FullTunnelPolicy.apply("""{"inbounds": [ broken-secret""")
        assertFalse(result.applied)
        assertFalse(result.safeMessage.contains("broken-secret"))
    }
}
