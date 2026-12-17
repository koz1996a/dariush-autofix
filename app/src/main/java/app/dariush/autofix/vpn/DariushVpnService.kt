package app.dariush.autofix.vpn

import android.net.VpnService

/**
 * VPN lifecycle entry point. The engine adapter will own the TUN descriptor
 * and must close it deterministically when the service is stopped.
 *
 * This foundation intentionally does not claim to establish a tunnel yet.
 */
class DariushVpnService : VpnService()
