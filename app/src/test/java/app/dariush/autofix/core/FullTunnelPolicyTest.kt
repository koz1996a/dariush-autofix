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
                "address": ["172.19.0.1/30", "fdfe:dcba:9876::1/126"],
                "route_address": ["10.0.0.0/8"],
                "route_exclude_address": ["192.168.0.0/16"],
                "include_package": ["com.example.allowed"],
                "exclude_package": ["com.example.excluded"]
              }]
            }
        """.trimIndent()
        val result = FullTunnelPolicy.apply(input, supportsIpv6 = true)
        assertTrue(result.applied)
        val tun = JSONObject(result.config!!).getJSONArray("inbounds").getJSONObject(0)
        assertTrue(tun.getBoolean("auto_route"))
        assertTrue(tun.getBoolean("strict_route"))
        assertEquals(listOf("0.0.0.0/0", "::/0"),
            (0 until tun.getJSONArray("route_address").length()).map { tun.getJSONArray("route_address").getString(it) })
        assertFalse(tun.has("route_exclude_address"))
        assertFalse(tun.has("route_exclude_address_set"))
        assertEquals(0, tun.getJSONArray("include_package").length())
        assertEquals(0, tun.getJSONArray("exclude_package").length())
        assertTrue(result.safeMessage.contains("not been started"))
    }

    @Test
    fun ipv4OnlyModeRemovesIpv6TunAddressAndDefaultRoute() {
        val input = """
            {"inbounds":[{"type":"tun","address":["172.19.0.1/30","fdfe:dcba:9876::1/126"]}]}
        """.trimIndent()
        val result = FullTunnelPolicy.apply(input, supportsIpv6 = false)
        assertTrue(result.applied)
        val tun = JSONObject(result.config!!).getJSONArray("inbounds").getJSONObject(0)
        assertEquals(listOf("172.19.0.1/30"),
            (0 until tun.getJSONArray("address").length()).map { tun.getJSONArray("address").getString(it) })
        assertEquals(listOf("0.0.0.0/0"),
            (0 until tun.getJSONArray("route_address").length()).map { tun.getJSONArray("route_address").getString(it) })
        assertTrue(result.safeMessage.contains("IPv4-only"))
    }

    @Test
    fun ipv4OnlyModeRejectsTunWithoutIpv4Address() {
        val input = """{"inbounds":[{"type":"tun","address":["fdfe:dcba:9876::1/126"]}]}"""
        val result = FullTunnelPolicy.apply(input, supportsIpv6 = false)
        assertFalse(result.applied)
        assertTrue(result.config == null)
    }

    @Test
    fun rejectsConfigWithoutTunInbound() {
        val result = FullTunnelPolicy.apply("""{"inbounds":[{"type":"mixed","listen_port":2080}]}""")
        assertFalse(result.applied)
        assertTrue(result.config == null)
    }

    @Test
    fun rejectsAmbiguousMultipleTunInbounds() {
        val result = FullTunnelPolicy.apply("""{"inbounds":[{"type":"tun"},{"type":"tun"}]}""")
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
