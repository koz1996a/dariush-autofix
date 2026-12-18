package app.dariush.autofix

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.graphics.Color
import android.widget.ScrollView
import android.text.InputType
import app.dariush.autofix.diagnostics.ProxyHttpsProbe
import app.dariush.autofix.diagnostics.TunnelConnectivityProbe
import app.dariush.autofix.core.NetworkFamilySupport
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
import app.dariush.autofix.core.VlessProfileConverter
import app.dariush.autofix.core.VmessProfileConverter
import app.dariush.autofix.core.TrojanProfileConverter
import app.dariush.autofix.core.ShadowsocksProfileConverter

class MainActivity : Activity() {
    private lateinit var vpnStatus: TextView
    private lateinit var profileInput: EditText
    private var pendingVpnConfig: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
            setBackgroundColor(Color.rgb(15, 20, 28))
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
        }
        fun sectionTitle(value: String): TextView = TextView(this).apply {
            text = value
            textSize = 16f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(18), 0, dp(8))
        }
        fun panel(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(28, 36, 48))
                cornerRadius = dp(16).toFloat()
            }
        }
        fun actionButton(label: String, onClick: (Button) -> Unit): Button =
            Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 14f
                setTextColor(Color.WHITE)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.rgb(43, 57, 75))
                    cornerRadius = dp(12).toFloat()
                }
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener { onClick(this) }
            }
        fun addAction(parent: LinearLayout, label: String, onClick: (Button) -> Unit) {
            parent.addView(actionButton(label, onClick), LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50)
            ).apply { bottomMargin = dp(8) })
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "Dariush AutoFix"
            textSize = 23f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "●  sing-box"
            textSize = 12f
            setTextColor(Color.rgb(91, 196, 137))
        })
        page.addView(header)
        page.addView(TextView(this).apply {
            text = "مدیریت کانفیگ و اتصال امن"
            textSize = 13f
            setTextColor(Color.rgb(153, 166, 183))
            setPadding(0, dp(4), 0, dp(18))
        })

        val statusPanel = panel()
        statusPanel.addView(TextView(this).apply {
            text = "وضعیت اتصال"
            textSize = 13f
            setTextColor(Color.rgb(160, 174, 192))
        })
        vpnStatus = TextView(this).apply {
            text = "آماده اتصال؛ هنوز متصل نشده‌اید"
            textSize = 16f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, dp(4))
        }
        statusPanel.addView(vpnStatus)
        page.addView(statusPanel)

        val connectionPanel = panel()
        val connect = Button(this).apply {
            text = "اتصال VPN"
            isAllCaps = false
            textSize = 17f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(35, 132, 91))
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener { startFullDeviceVpn(this) }
        }
        connectionPanel.addView(connect, LinearLayout.LayoutParams(-1, dp(58)))
        val stop = Button(this).apply {
            text = "قطع اتصال"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(130, 54, 60))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                startService(Intent(this@MainActivity, DariushVpnService::class.java)
                    .setAction(DariushVpnService.ACTION_STOP))
                vpnStatus.text = "درخواست قطع اتصال ارسال شد."
            }
        }
        connectionPanel.addView(stop, LinearLayout.LayoutParams(-1, dp(48)).apply {
            topMargin = dp(8)
        })
        page.addView(connectionPanel, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(12)
        })

        page.addView(sectionTitle("کانفیگ فعال"))
        val profilePanel = panel()
        profileInput = EditText(this).apply {
            hint = "لینک کانفیگ یا متن سابسکریپشن را وارد کنید\nvless://  •  vmess://  •  trojan://  •  ss://"
            setHintTextColor(Color.rgb(130, 145, 164))
            setTextColor(Color.WHITE)
            textSize = 13f
            minLines = 4
            maxLines = 7
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(19, 26, 36))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.rgb(55, 69, 87))
            }
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        profilePanel.addView(profileInput, LinearLayout.LayoutParams(-1, -2))
        addAction(profilePanel, "＋  افزودن / واردکردن سابسکریپشن") { button ->
            val url = profileInput.text.toString().trim()
            button.isEnabled = false
            vpnStatus.text = "در حال دریافت سابسکریپشن..."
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
        addAction(profilePanel, "خواندن متن سابسکریپشن") {
            val result = SubscriptionDecoder.decode(profileInput.text.toString())
            if (result.profiles.isNotEmpty()) profileInput.setText(result.profiles.joinToString("\n"))
            vpnStatus.text = result.safeSummary
        }
        addAction(profilePanel, "ذخیره امن کانفیگ روی گوشی") {
            val raw = profileInput.text.toString()
            val inspection = ProfileParser.inspect(raw)
            if (!inspection.recognized) vpnStatus.text = inspection.safeSummary
            else try {
                LocalProfileStore(this@MainActivity).save(raw)
                vpnStatus.text = "کانفیگ به‌صورت رمزگذاری‌شده ذخیره شد؛ هنوز تست یا متصل نشده است."
            } catch (_: Exception) {
                vpnStatus.text = "ذخیره امن کانفیگ انجام نشد."
            }
        }
        addAction(profilePanel, "بارگذاری کانفیگ ذخیره‌شده") {
            try {
                val saved = LocalProfileStore(this@MainActivity).load()
                if (saved == null) vpnStatus.text = "کانفیگ ذخیره‌شده‌ای وجود ندارد."
                else {
                    profileInput.setText(saved)
                    vpnStatus.text = "کانفیگ از حافظه امن بارگذاری شد."
                }
            } catch (_: Exception) { vpnStatus.text = "خواندن کانفیگ ذخیره‌شده ناموفق بود." }
        }
        addAction(profilePanel, "مخزن‌های رایگان کانفیگ") {
            showPublicSources()
        }
        page.addView(profilePanel)

        page.addView(sectionTitle("ابزارهای بررسی و تعمیر"))
        val toolsPanel = panel()
        addAction(toolsPanel, "تست اولیه پورت سرور (TCP؛ نه تست اینترنت)") { button ->
            val raw = profileInput.text.toString()
            button.isEnabled = false
            vpnStatus.text = "در حال تست پورت‌های سرور..."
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
        addAction(toolsPanel, "تست واقعی اینترنت از داخل VPN") { button ->
            button.isEnabled = false
            vpnStatus.text = "در حال آزمایش HTTPS از مسیر VPN فعال..."
            Thread {
                val report = TunnelConnectivityProbe.test(this@MainActivity)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        button.isEnabled = true
                        vpnStatus.text = report.summary
                    }
                }
            }.start()
        }
        addAction(toolsPanel, "بررسی همه کانفیگ‌ها") {
            vpnStatus.text = BatchProfileInspector.inspect(profileInput.text.toString()).safeSummary
        }
        addAction(toolsPanel, "بررسی فرمت کانفیگ") {
            vpnStatus.text = ProfileParser.inspect(profileInput.text.toString()).safeSummary
        }
        addAction(toolsPanel, "اعتبارسنجی JSON با sing-box") { button ->
            val config = profileInput.text.toString()
            button.isEnabled = false
            vpnStatus.text = "در حال اعتبارسنجی با موتور sing-box..."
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
        addAction(toolsPanel, "اعمال مسیر‌دهی تمام‌ترافیک") {
            val networkFamily = NetworkFamilySupport.detect(this@MainActivity)
            val result = app.dariush.autofix.core.FullTunnelPolicy.apply(
                profileInput.text.toString(),
                networkFamily.supportsIpv6
            )
            if (result.applied && result.config != null) profileInput.setText(result.config)
            vpnStatus.text = result.safeMessage + "\n" + networkFamily.detail
        }
        addAction(toolsPanel, "حذف کانفیگ ذخیره‌شده") {
            try {
                LocalProfileStore(this@MainActivity).clear()
                vpnStatus.text = "کانفیگ ذخیره‌شده حذف شد."
            } catch (_: Exception) { vpnStatus.text = "حذف کانفیگ ناموفق بود." }
        }
        page.addView(toolsPanel)

        page.addView(sectionTitle("تست دسترسی یوتیوب از پراکسی"))
        val proxyPanel = panel()
        val proxyPort = EditText(this).apply {
            hint = "پورت پراکسی محلی، مثلاً 10808"
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        proxyPanel.addView(proxyPort)
        addAction(proxyPanel, "تست اتصال یوتیوب") { button ->
            val port = proxyPort.text.toString().toIntOrNull()
            if (port == null || port !in 1..65535) vpnStatus.text = "یک پورت معتبر وارد کنید."
            else {
                button.isEnabled = false
                vpnStatus.text = "در حال تست پراکسی..."
                Thread {
                    val result = ProxyHttpsProbe.youtube(port)
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            button.isEnabled = true
                            vpnStatus.text = result.message +
                                (result.elapsedMs?.let { " ($it ms)" } ?: "") +
                                "\nاین تست به‌تنهایی مسیر‌دهی VPN اندروید را تأیید نمی‌کند."
                        }
                    }
                }.start()
            }
        }
        page.addView(proxyPanel)
        page.addView(TextView(this).apply {
            text = "Dariush AutoFix  •  Powered by sing-box\nاطلاعات کانفیگ را در فضای عمومی منتشر نکنید."
            textSize = 11f
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.rgb(116, 130, 148))
            setPadding(0, dp(22), 0, dp(8))
        })

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(15, 20, 28))
            addView(page)
        })
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showPublicSources() {
        val sources = app.dariush.autofix.core.PublicSubscriptionSources.all
        AlertDialog.Builder(this)
            .setTitle("مخزن‌های عمومی و رایگان")
            .setItems(sources.map { it.name }.toTypedArray()) { _, index ->
                val source = sources[index]
                profileInput.setText(source.url)
                vpnStatus.text = "در حال دریافت از ${source.name} ..."
                Thread {
                    val result = SubscriptionFetcher.fetch(source.url)
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            if (result.profiles.isNotEmpty()) {
                                profileInput.setText(result.profiles.joinToString("\n"))
                            }
                            vpnStatus.text = "${source.name}: ${result.safeSummary} پروفایل‌های واردشده هنوز باید جداگانه تست شوند."
                        }
                    }
                }.start()
            }
            .setNegativeButton("انصراف", null)
            .show()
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
        val rawInput = profileInput.text.toString().trim()
        button.isEnabled = false
        vpnStatus.text = "Preparing profile, applying full-device routes, and validating with sing-box..."
        Thread {
            data class PreparedProfile(val success: Boolean, val config: String?, val safeMessage: String)
            val conversion: PreparedProfile? = when {
                rawInput.lineSequence().map(String::trim).any { it.startsWith("vless://", ignoreCase = true) } ->
                    VlessProfileConverter.convert(rawInput).let { PreparedProfile(it.success, it.config, it.safeMessage) }
                rawInput.lineSequence().map(String::trim).any { it.startsWith("vmess://", ignoreCase = true) } ->
                    VmessProfileConverter.convert(rawInput).let { PreparedProfile(it.success, it.config, it.safeMessage) }
                rawInput.lineSequence().map(String::trim).any { it.startsWith("trojan://", ignoreCase = true) } ->
                    TrojanProfileConverter.convert(rawInput).let { PreparedProfile(it.success, it.config, it.safeMessage) }
                rawInput.lineSequence().map(String::trim).any { it.startsWith("ss://", ignoreCase = true) } ->
                    ShadowsocksProfileConverter.convert(rawInput).let { PreparedProfile(it.success, it.config, it.safeMessage) }
                else -> null
            }
            val sourceConfig = when {
                conversion != null && conversion.success -> conversion.config.orEmpty()
                conversion != null -> ""
                rawInput.startsWith("{") -> rawInput
                else -> ""
            }
            val networkFamily = NetworkFamilySupport.detect(this@MainActivity)
            val policy = if (sourceConfig.isNotEmpty()) {
                app.dariush.autofix.core.FullTunnelPolicy.apply(sourceConfig, networkFamily.supportsIpv6)
            } else {
                app.dariush.autofix.core.FullTunnelPolicy.Result(
                    false,
                    safeMessage = conversion?.safeMessage
                        ?: "Paste a complete sing-box JSON config or a supported VLESS, VMess, Trojan, or Shadowsocks link."
                )
            }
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
                // Show the generated sing-box JSON so the user can inspect or save it.
                if (conversion?.success == true) profileInput.setText(policy.config)
                if (validation?.valid != true) {
                    vpnStatus.text = validation?.safeMessage ?: "Configuration validation failed. No VPN was started."
                    return@runOnUiThread
                }
                pendingVpnConfig = policy.config
                vpnStatus.text = policy.safeMessage + "\n" + networkFamily.detail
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
