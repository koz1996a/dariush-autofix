package app.dariush.autofix

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.ScrollView
import android.text.InputType
import app.dariush.autofix.diagnostics.ProxyHttpsProbe
import app.dariush.autofix.vpn.DariushVpnService
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import app.dariush.autofix.core.ProfileParser
import app.dariush.autofix.core.BatchProfileInspector
import app.dariush.autofix.core.EndpointProbe
import app.dariush.autofix.core.LocalProfileStore
import app.dariush.autofix.core.SubscriptionDecoder
import app.dariush.autofix.core.SubscriptionFetcher
import app.dariush.autofix.core.SingBoxConfigValidator

class MainActivity : Activity() {
    private lateinit var vpnStatus: TextView
    private lateinit var profileInput: EditText
    private var pendingVpnConfig: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 28)
        }
        root.addView(TextView(this).apply { text = "Dariush AutoFix"; textSize = 26f })
        vpnStatus = TextView(this).apply {
            textSize = 15f
            text = "VPN engine: ready to initialize; disconnected."
            setPadding(0, 20, 0, 20)
        }
        root.addView(vpnStatus)
        root.addView(Button(this).apply {
            text = "Grant Android VPN permission"
            setOnClickListener { requestVpnPermission() }
        })

        root.addView(Button(this).apply {
            text = "Start full-device VPN (sing-box JSON)"
            setOnClickListener { startFullDeviceVpn(this) }
        })
        root.addView(Button(this).apply {
            text = "Stop VPN"
            setOnClickListener {
                startService(Intent(this@MainActivity, DariushVpnService::class.java).setAction(DariushVpnService.ACTION_STOP))
                vpnStatus.text = "VPN stop requested."
            }
        })
        root.addView(TextView(this).apply {
            text = "Paste profile links, subscription content, or an HTTPS subscription URL."
            setPadding(0, 24, 0, 8)
        })
        profileInput = EditText(this).apply {
            hint = "vless://…\\ntrojan://…\\nss://…\\n..."
            minLines = 4
            maxLines = 8
        }
        root.addView(profileInput)
        root.addView(Button(this).apply {
            text = "Import HTTPS subscription"
            setOnClickListener {
                val url = profileInput.text.toString().trim()
                isEnabled = false
                val button = this
                vpnStatus.text = "Fetching subscription over HTTPS..."
                Thread {
                    val result = SubscriptionFetcher.fetch(url)
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            button.isEnabled = true
                            if (result.profiles.isNotEmpty() && profileInput.text.toString().trim() == url) {
                                profileInput.setText(result.profiles.joinToString("\n"))
                            }
                            vpnStatus.text = result.safeSummary
                        }
                    }
                }.start()
            }
        })
        root.addView(Button(this).apply {
            text = "Decode subscription content"
            setOnClickListener {
                val result = SubscriptionDecoder.decode(profileInput.text.toString())
                if (result.profiles.isNotEmpty()) {
                    profileInput.setText(result.profiles.joinToString("\n"))
                }
                vpnStatus.text = result.safeSummary
            }
        })
        root.addView(Button(this).apply {
            text = "Inspect profile format"
            setOnClickListener {
                vpnStatus.text = ProfileParser.inspect(profileInput.text.toString()).safeSummary
            }
        })
        root.addView(Button(this).apply {
            text = "Inspect all profiles (batch)"
            setOnClickListener {
                vpnStatus.text = BatchProfileInspector.inspect(profileInput.text.toString()).safeSummary
            }
        })
        root.addView(Button(this).apply {
            text = "Test server ports (TCP)"
            setOnClickListener {
                val raw = profileInput.text.toString()
                val button = this
                button.isEnabled = false
                vpnStatus.text = "Testing server endpoint ports... This does not start a VPN."
                Thread {
                    val report = EndpointProbe.test(raw)
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            button.isEnabled = true
                            vpnStatus.text = report.summary
                        }
                    }
                }.start()
            }
        })
        root.addView(Button(this).apply {
            text = "Validate sing-box JSON config"
            setOnClickListener {
                val config = profileInput.text.toString()
                val button = this
                button.isEnabled = false
                vpnStatus.text = "Validating configuration with official sing-box engine..."
                Thread {
                    val result = SingBoxConfigValidator.validate(this@MainActivity, config)
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            button.isEnabled = true
                            vpnStatus.text = result.safeMessage
                        }
                    }
                }.start()
            }
        })
        root.addView(Button(this).apply {
            text = "Apply full-device VPN routing to sing-box JSON"
            setOnClickListener {
                val result = app.dariush.autofix.core.FullTunnelPolicy.apply(profileInput.text.toString())
                if (result.applied && result.config != null) {
                    profileInput.setText(result.config)
                }
                vpnStatus.text = result.safeMessage
            }
        })
        root.addView(Button(this).apply {
            text = "Save profile encrypted on this device"
            setOnClickListener {
                val raw = profileInput.text.toString()
                val inspection = ProfileParser.inspect(raw)
                if (!inspection.recognized) {
                    vpnStatus.text = inspection.safeSummary
                } else {
                    try {
                        LocalProfileStore(this@MainActivity).save(raw)
                        vpnStatus.text = "Profile encrypted and saved on this device. It has not been tested or connected."
                    } catch (_: Exception) {
                        vpnStatus.text = "Could not save this profile securely. No connection was started."
                    }
                }
            }
        })
        root.addView(Button(this).apply {
            text = "Load saved profile"
            setOnClickListener {
                try {
                    val saved = LocalProfileStore(this@MainActivity).load()
                    if (saved == null) {
                        vpnStatus.text = "No saved profile is available on this device."
                    } else {
                        profileInput.setText(saved)
                        vpnStatus.text = "Saved profile decrypted locally. It has not been tested or connected."
                    }
                } catch (_: Exception) {
                    vpnStatus.text = "Could not decrypt the saved profile. No profile details were logged."
                }
            }
        })
        root.addView(Button(this).apply {
            text = "Delete saved profile"
            setOnClickListener {
                try {
                    LocalProfileStore(this@MainActivity).clear()
                    vpnStatus.text = "Saved profile deleted from local app storage."
                } catch (_: Exception) {
                    vpnStatus.text = "Could not delete the saved profile."
                }
            }
        })
        val proxyPort = EditText(this).apply {
            hint = "Local HTTP proxy port (running engine)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        root.addView(proxyPort)
        root.addView(Button(this).apply {
            text = "Test YouTube via local proxy"
            setOnClickListener {
                val port = proxyPort.text.toString().toIntOrNull()
                if (port == null || port !in 1..65535) {
                    vpnStatus.text = "Enter a valid local HTTP proxy port."
                } else {
                    val button = this
                    button.isEnabled = false
                    vpnStatus.text = "Testing local proxy..."
                    Thread {
                        val result = ProxyHttpsProbe.youtube(port)
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed) {
                                button.isEnabled = true
                                vpnStatus.text = result.message +
                                    (result.elapsedMs?.let { " ($it ms)" } ?: "") +
                                    "\\nThis does not verify Android VPN routing."
                            }
                        }
                    }.start()
                }
            }
        })
        root.addView(TextView(this).apply {
            text = "Profiles are encrypted on this device. Do not share credentials in public issues."
            textSize = 12f
            setPadding(0, 20, 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun requestVpnPermission() {
        val intent = VpnService.prepare(this)
        if (intent == null) {
            vpnStatus.text = "Android VPN permission is already granted. Paste a complete sing-box JSON configuration and start the VPN when ready."
        } else {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_VPN_PERMISSION)
        }
    }

    @Deprecated("Compatibility callback for the minimal Activity foundation")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_VPN_PERMISSION) {
            if (resultCode == RESULT_OK) {
                if (pendingVpnConfig != null) {
                    vpnStatus.text = "VPN permission granted. Starting the validated configuration..."
                    startPendingVpn()
                } else {
                    vpnStatus.text = "VPN permission granted. No configuration was started."
                }
            } else {
                pendingVpnConfig = null
                vpnStatus.text = "VPN permission was not granted. No connection has been started."
            }
        }
    }

    private fun startFullDeviceVpn(button: Button) {
        val rawConfig = profileInput.text.toString().trim()
        if (!rawConfig.startsWith("{")) {
            val inspection = ProfileParser.inspect(rawConfig)
            vpnStatus.text = when {
                rawConfig.startsWith("vless://", ignoreCase = true) ||
                    rawConfig.startsWith("vmess://", ignoreCase = true) ||
                    rawConfig.startsWith("trojan://", ignoreCase = true) ||
                    rawConfig.startsWith("ss://", ignoreCase = true) ->
                    "A proxy profile link was detected, not sing-box JSON. The current Start button requires a complete sing-box JSON config; link-to-JSON conversion is not yet connected. No VPN was started."
                rawConfig.startsWith("http://", ignoreCase = true) ||
                    rawConfig.startsWith("https://", ignoreCase = true) ->
                    "A subscription URL was detected. Fetch and decode the subscription first, then convert a supported profile to sing-box JSON. No VPN was started."
                !inspection.recognized -> inspection.safeSummary + " No VPN was started."
                else -> "This input is not a sing-box JSON configuration. No VPN was started."
            }
            return
        }
        button.isEnabled = false
        vpnStatus.text = "Applying full-device routes and validating with sing-box..."
        Thread {
            val policy = app.dariush.autofix.core.FullTunnelPolicy.apply(rawConfig)
            val validation = if (policy.applied && policy.config != null) {
                SingBoxConfigValidator.validate(this@MainActivity, policy.config)
            } else null
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                button.isEnabled = true
                if (!policy.applied || policy.config == null) {
                    vpnStatus.text = policy.safeMessage
                    return@runOnUiThread
                }
                if (validation?.valid != true) {
                    vpnStatus.text = validation?.safeMessage ?: "Configuration validation failed. No VPN was started."
                    return@runOnUiThread
                }
                pendingVpnConfig = policy.config
                val permissionIntent = VpnService.prepare(this@MainActivity)
                if (permissionIntent == null) {
                    startPendingVpn()
                } else {
                    @Suppress("DEPRECATION")
                    startActivityForResult(permissionIntent, REQUEST_VPN_PERMISSION)
                }
            }
        }.start()
    }

    private fun startPendingVpn() {
        val config = pendingVpnConfig ?: run {
            vpnStatus.text = "No validated sing-box configuration is waiting to start."
            return
        }
        val intent = Intent(this, DariushVpnService::class.java)
            .setAction(DariushVpnService.ACTION_START)
            .putExtra(DariushVpnService.EXTRA_CONFIG, config)
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            vpnStatus.text = "VPN engine startup requested. The notification will report whether the engine starts; connectivity is not yet verified."
        } catch (_: Exception) {
            vpnStatus.text = "Android could not start the VPN service."
        } finally {
            pendingVpnConfig = null
        }
    }

    companion object { private const val REQUEST_VPN_PERMISSION = 4102 }
}
