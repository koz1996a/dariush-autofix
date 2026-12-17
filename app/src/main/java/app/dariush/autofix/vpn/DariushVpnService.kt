package app.dariush.autofix.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.system.OsConstants
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface
import io.nekohasekai.libbox.InterfaceTypeWIFI
import io.nekohasekai.libbox.InterfaceTypeCellular
import io.nekohasekai.libbox.InterfaceTypeEthernet
import io.nekohasekai.libbox.InterfaceTypeOther
import app.dariush.autofix.core.LibboxRuntime
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import java.net.Inet6Address
import java.net.NetworkInterface as JavaNetworkInterface

/**
 * Owns the Android VPN lifecycle and the sing-box command server.
 *
 * The engine is only reported as running after startOrReloadService succeeds.
 * The retained ParcelFileDescriptor is closed on every stop/error path.
 */
class DariushVpnService : VpnService() {
    private var tunDescriptor: ParcelFileDescriptor? = null
    private var commandServer: CommandServer? = null
    @Volatile private var starting = false
    @Volatile private var stopRequested = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRequested = true
                stopTunnel()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val config = intent.getStringExtra(EXTRA_CONFIG).orEmpty()
                if (config.isBlank() || config.toByteArray(Charsets.UTF_8).size > MAX_CONFIG_BYTES) {
                    stopWithError("Configuration is empty or exceeds the 1 MiB limit.")
                    return START_NOT_STICKY
                }
                stopRequested = false
                startForeground(NOTIFICATION_ID, buildNotification("Starting VPN engine…"))
                if (!starting && commandServer == null) {
                    starting = true
                    Thread({ startTunnel(config) }, "Dariush-Libbox-Start").start()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startTunnel(config: String) {
        try {
            LibboxRuntime.initialize(this)
            val platform = createPlatformInterface()
            val handler = createCommandServerHandler()
            val server = CommandServer(handler, platform)
            try {
                server.start()
                check(!stopRequested) { "VPN start was cancelled." }
                server.startOrReloadService(config, OverrideOptions())
                check(!stopRequested) { "VPN start was cancelled." }
            } catch (error: Throwable) {
                runCatching { server.closeService() }
                runCatching { server.close() }
                throw error
            }
            commandServer = server
            updateNotification("VPN engine started. Connectivity is not yet verified.")
        } catch (error: Throwable) {
            Log.e(TAG, "VPN engine startup failed (" + error.javaClass.simpleName + ")")
            closeTun()
            stopWithError("VPN engine could not start. Check the configuration and try again.")
        } finally {
            starting = false
        }
    }

    private fun createPlatformInterface(): PlatformInterface {
        val type = PlatformInterface::class.java
        val proxy = Proxy.newProxyInstance(type.classLoader, arrayOf(type), InvocationHandler { _, method, args ->
            when (method.name) {
                "openTun" -> openTun(requireNotNull(args?.getOrNull(0)))
                "autoDetectInterfaceControl" -> { protect((args?.get(0) as Number).toInt()); null }
                "usePlatformAutoDetectInterfaceControl" -> true
                "underNetworkExtension", "underAppStore", "includeAllNetworks",
                "usePlatformBridge", "usePlatformShell" -> false
                "tailscaleHostname" -> "Android"
                "registerMyInterface", "clearDNSCache", "sendNotification", "cancelNotification",
                "startDefaultInterfaceMonitor", "closeDefaultInterfaceMonitor",
                "startNeighborMonitor", "closeNeighborMonitor", "checkPlatformShell" -> null
                "localDNSTransport" -> null
                "getInterfaces" -> networkInterfacesIterator(method.returnType)
                "readWIFIState" -> Class.forName("io.nekohasekai.libbox.WIFIState")
                    .getConstructor(String::class.java, String::class.java).newInstance("", "")
                "findConnectionOwner" -> Class.forName("io.nekohasekai.libbox.ConnectionOwner")
                    .getDeclaredConstructor().newInstance()
                "lookupUser", "openShellSession", "readSystemSSHHostKey", "lookupSFTPServer" ->
                    throw UnsupportedOperationException("This optional platform feature is not available.")
                "equals" -> proxyEquals(args?.getOrNull(0), this)
                "hashCode" -> System.identityHashCode(this)
                "toString" -> "DariushPlatformInterface"
                else -> defaultValue(method.returnType)
            }
        }) as PlatformInterface
        return proxy
    }

    private fun createCommandServerHandler(): CommandServerHandler {
        val type = CommandServerHandler::class.java
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type), InvocationHandler { _, method, args ->
            when (method.name) {
                "connectSSHAgent" -> -1
                "getSystemProxyStatus" -> {
                    val status = Class.forName("io.nekohasekai.libbox.SystemProxyStatus")
                    status.constructors.first { it.parameterCount == 2 }.newInstance(false, false)
                }
                "serviceReload", "setSystemProxyEnabled" -> null
                "serviceStop" -> { stopTunnel(fromEngine = true); null }
                "triggerNativeCrash" -> throw UnsupportedOperationException("Native crash trigger is disabled.")
                "writeDebugMessage" -> null
                "equals" -> proxyEquals(args?.getOrNull(0), this)
                "hashCode" -> System.identityHashCode(this)
                "toString" -> "DariushCommandServerHandler"
                else -> defaultValue(method.returnType)
            }
        }) as CommandServerHandler
    }

    private fun openTun(options: Any): Int {
        check(VpnService.prepare(this) == null) { "Android VPN permission has not been granted." }
        val builder = Builder().setSession("Dariush AutoFix")
        val mtu = invokeNoArg(options, "getMTU") as? Number
        if (mtu != null && mtu.toInt() in 576..9000) builder.setMtu(mtu.toInt())

        forEachPrefix(invokeNoArg(options, "getInet4Address")) { address, prefix ->
            builder.addAddress(address, prefix)
        }
        forEachPrefix(invokeNoArg(options, "getInet6Address")) { address, prefix ->
            builder.addAddress(address, prefix)
        }

        val autoRoute = invokeNoArg(options, "getAutoRoute") as? Boolean ?: false
        if (autoRoute) {
            forEachString(invokeNoArg(options, "getDNSServerAddress")) { dns ->
                if (dns.isNotBlank()) builder.addDnsServer(dns)
            }
            var routeCount = 0
            for (name in listOf("getInet4RouteAddress", "getInet6RouteAddress")) {
                forEachPrefix(invokeNoArg(options, name)) { address, prefix ->
                    builder.addRoute(address, prefix)
                    routeCount++
                }
            }
            if (routeCount == 0) {
                for (name in listOf("getInet4RouteRange", "getInet6RouteRange")) {
                    forEachPrefix(invokeNoArg(options, name)) { address, prefix ->
                        builder.addRoute(address, prefix)
                    }
                }
            }
            forEachString(invokeNoArg(options, "getIncludePackage")) { packageName ->
                if (packageName.isNotBlank()) builder.addAllowedApplication(packageName)
            }
            forEachString(invokeNoArg(options, "getExcludePackage")) { packageName ->
                if (packageName.isNotBlank()) builder.addDisallowedApplication(packageName)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
        val established = builder.establish() ?: error("Android refused to establish the VPN interface.")
        closeTun()
        tunDescriptor = established
        return established.fd
    }

    private fun forEachPrefix(iterator: Any?, action: (String, Int) -> Unit) {
        if (iterator == null) return
        while ((invokeNoArg(iterator, "hasNext") as? Boolean) == true) {
            val prefix = invokeNoArg(iterator, "next") ?: break
            val address = (invokeNoArg(prefix, "getAddress") ?: invokeNoArg(prefix, "address"))?.toString()
                ?: error("Invalid route address supplied by sing-box.")
            val length = (invokeNoArg(prefix, "getPrefix") ?: invokeNoArg(prefix, "prefix")) as? Number
                ?: error("Invalid route prefix supplied by sing-box.")
            action(address, length.toInt())
        }
    }

    private fun forEachString(iterator: Any?, action: (String) -> Unit) {
        if (iterator == null) return
        while ((invokeNoArg(iterator, "hasNext") as? Boolean) == true) {
            action(invokeNoArg(iterator, "next")?.toString().orEmpty())
        }
    }


    /**
     * Return physical Android network interfaces to libbox. An empty iterator
     * can prevent sing-box from discovering the Wi-Fi/cellular egress interface.
     */
    private fun networkInterfacesIterator(iteratorType: Class<*>): Any {
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val javaInterfaces = runCatching {
            JavaNetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        }.getOrDefault(emptyList())
        val result = mutableListOf<LibboxNetworkInterface>()

        for (network in connectivity.allNetworks) {
            val properties = connectivity.getLinkProperties(network) ?: continue
            val capabilities = connectivity.getNetworkCapabilities(network) ?: continue
            val name = properties.interfaceName?.takeIf { it.isNotBlank() } ?: continue
            if (name == "dariush-tun") continue
            val physical = javaInterfaces.firstOrNull { it.name == name } ?: continue

            val type = when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> InterfaceTypeWIFI
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> InterfaceTypeCellular
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> InterfaceTypeEthernet
                else -> InterfaceTypeOther
            }
            val flags = runCatching {
                var value = 0
                if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    value = value or OsConstants.IFF_UP or OsConstants.IFF_RUNNING
                }
                if (physical.isLoopback) value = value or OsConstants.IFF_LOOPBACK
                if (physical.isPointToPoint) value = value or OsConstants.IFF_POINTOPOINT
                if (physical.supportsMulticast()) value = value or OsConstants.IFF_MULTICAST
                value
            }.getOrDefault(0)
            val addresses = runCatching {
                physical.interfaceAddresses.map { item ->
                    val host = if (item.address is Inet6Address) {
                        Inet6Address.getByAddress(item.address.address).hostAddress
                    } else item.address.hostAddress
                    "$host/${item.networkPrefixLength}"
                }
            }.getOrDefault(emptyList())
            val dns = properties.dnsServers.mapNotNull { it.hostAddress }
            val searchDomains = properties.domains?.split(Regex("[,\\s]+"))?.filter { it.isNotEmpty() }.orEmpty()
            val gateways = properties.routes
                .filter { it.destination.prefixLength == 0 }
                .mapNotNull { it.gateway }
                .filterNot { it.isAnyLocalAddress }
                .mapNotNull { it.hostAddress }
            val mtu = runCatching { physical.mtu }.getOrDefault(0)
            val metered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

            result.add(
                LibboxNetworkInterface(
                    index = physical.index,
                    mtu = mtu,
                    name = name,
                    addresses = addresses,
                    flags = flags,
                    type = type,
                    dnsServer = dns,
                    dnsSearchDomain = searchDomains,
                    gateway = gateways,
                    metered = metered
                )
            )
        }

        val iteratorIndex = java.util.concurrent.atomic.AtomicInteger(0)
        val handler = InvocationHandler { _, method, _ ->
            when (method.name) {
                "hasNext" -> iteratorIndex.get() < result.size
                "next" -> result.getOrNull(iteratorIndex.getAndIncrement())
                "toString" -> "DariushNetworkInterfaceIterator(${result.size})"
                else -> defaultValue(method.returnType)
            }
        }
        return Proxy.newProxyInstance(iteratorType.classLoader, arrayOf(iteratorType), handler)
    }

    private fun emptyIteratorProxy(className: String): Any {
        val type = Class.forName(className)
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type), InvocationHandler { _, method, _ ->
            when (method.name) {
                "hasNext" -> false
                "next" -> null
                "toString" -> "EmptyLibboxIterator"
                else -> defaultValue(method.returnType)
            }
        })
    }

    private fun invokeNoArg(target: Any, name: String): Any? =
        target.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == 0 }?.invoke(target)

    private fun defaultValue(type: Class<*>): Any? = when (type) {
        java.lang.Boolean.TYPE -> false
        java.lang.Integer.TYPE, java.lang.Short.TYPE, java.lang.Byte.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        java.lang.Void.TYPE -> null
        else -> null
    }

    private fun proxyEquals(other: Any?, self: Any): Boolean = self === other

    private fun stopTunnel(fromEngine: Boolean = false) {
        val server = commandServer
        commandServer = null
        if (server != null) {
            if (!fromEngine) runCatching { server.closeService() }
            runCatching { server.close() }
        }
        closeTun()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun closeTun() {
        runCatching { tunDescriptor?.close() }
        tunDescriptor = null
    }

    private fun stopWithError(message: String) {
        updateNotification(message.take(180))
        closeTun()
        commandServer?.let {
            runCatching { it.closeService() }
            runCatching { it.close() }
        }
        commandServer = null
        stopSelf()
    }

    private fun buildNotification(message: String): Notification {
        val channelId = "dariush_vpn"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(channelId, "Dariush VPN", NotificationManager.IMPORTANCE_LOW)
            )
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }.setContentTitle("Dariush AutoFix")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setOngoing(commandServer != null || starting)
            .build()
    }

    private fun updateNotification(message: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    override fun onRevoke() {
        stopTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "app.dariush.autofix.vpn.START"
        const val ACTION_STOP = "app.dariush.autofix.vpn.STOP"
        const val EXTRA_CONFIG = "sing_box_config"
        private const val TAG = "DariushVpnService"
        private const val NOTIFICATION_ID = 7104
        private const val MAX_CONFIG_BYTES = 1_048_576
    }
}
