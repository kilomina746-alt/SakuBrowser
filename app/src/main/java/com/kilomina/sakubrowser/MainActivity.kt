package com.kilomina.sakubrowser

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.media.AudioManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Environment
import android.util.Rational
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.SslErrorHandler
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {
    private data class BrowserTab(val id: Int, val view: WebView, var title: String = "Tab baru")
    private data class Bookmark(val title: String, val url: String)

    private lateinit var address: EditText
    private lateinit var progress: ProgressBar
    private lateinit var tabStrip: LinearLayout
    private lateinit var webContainer: FrameLayout
    private lateinit var downloads: DownloadManager
    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabId = 0
    private var nextTabId = 1
    private val prefs by lazy { getSharedPreferences("browser_settings", Context.MODE_PRIVATE) }
    private val homeUrl = "https://saku.local/home"

    private val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        downloads = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        buildInterface()
        createTab(homeUrl)
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 8, 8, 4)
            setBackgroundColor(Color.rgb(246, 248, 252))
        }
        address = EditText(this).apply {
            hint = "Cari atau masukkan alamat"
            setSingleLine(true)
            textSize = 14f
            setPadding(12, 4, 12, 4)
            setBackgroundColor(Color.WHITE)
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_DONE) {
                    navigate(text.toString()); true
                } else false
            }
        }
        top.addView(address, LinearLayout.LayoutParams(0, 46, 1f))
        top.addView(makeButton("GO") { navigate(address.text.toString()) })
        root.addView(top)

        tabStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(6, 2, 6, 2)
        }
        val tabScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabStrip)
            setBackgroundColor(Color.rgb(239, 243, 249))
        }
        tabScroll.visibility = View.GONE
        root.addView(tabScroll, LinearLayout.LayoutParams(-1, 0))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        root.addView(progress, LinearLayout.LayoutParams(-1, 3))
        webContainer = FrameLayout(this)
        root.addView(webContainer, LinearLayout.LayoutParams(-1, 0, 1f))

        val menuBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(8, 4, 12, 4)
            setBackgroundColor(Color.WHITE)
        }
        val homeMenu = makeButton("🏠") { showBrowserMenu() }.apply {
            textSize = 24f
            minWidth = 52
            minimumWidth = 52
            contentDescription = "Beranda dan semua menu"
            setBackgroundColor(Color.TRANSPARENT)
        }
        menuBar.addView(homeMenu, LinearLayout.LayoutParams(56, 48))
        root.addView(menuBar, LinearLayout.LayoutParams(-1, 52))
        setContentView(root)
    }

    private fun makeButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 11f
            isAllCaps = false
            minWidth = 44
            minimumWidth = 44
            minHeight = 44
            minimumHeight = 44
            setPadding(6, 2, 6, 2)
            setOnClickListener { action() }
        }

    private fun createTab(url: String? = null) {
        val id = nextTabId++
        val web = WebView(this)
        val tab = BrowserTab(id, web)
        tabs.add(tab)
        configureWebView(tab)
        switchTab(id)
        if (url == homeUrl || url.isNullOrBlank()) loadHome(web) else web.loadUrl(url)
    }


    private fun showBrowserMenu() {
        val night = isNightMode()
        val pageBg = if (night) Color.rgb(24, 28, 36) else Color.rgb(239, 243, 249)
        val tileBg = if (night) Color.rgb(43, 49, 60) else Color.WHITE
        val textColor = if (night) Color.WHITE else Color.rgb(32, 33, 36)
        fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(pageBg)
                cornerRadius = dp(24).toFloat()
            }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heading = TextView(this).apply {
            text = "Saku Browser"
            textSize = 24f
            setTextColor(textColor)
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(heading, LinearLayout.LayoutParams(0, dp(54), 1f))
        val close = TextView(this).apply {
            text = "×"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(textColor)
            isClickable = true
        }
        header.addView(close, LinearLayout.LayoutParams(dp(48), dp(54)))
        panel.addView(header)

        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun iconFor(label: String): String = when (label) {
            "Tab baru" -> "＋"
            "Daftar tab" -> "▣"
            "Bookmark" -> "☆"
            "Riwayat" -> "◷"
            "Download" -> "↓"
            "Cari halaman" -> "⌕"
            "Mode desktop" -> "▤"
            "Muat ulang" -> "↻"
            "Beranda" -> "⌂"
            "Kembali" -> "‹"
            "Terjemahkan halaman" -> "文"
            else -> "•"
        }
        fun tile(label: String, action: () -> Unit): LinearLayout {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
                background = GradientDrawable().apply {
                    setColor(tileBg)
                    cornerRadius = dp(13).toFloat()
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    menuDialog.dismiss()
                    action()
                }
            }
            val symbol = TextView(this).apply {
                text = iconFor(label)
                textSize = 23f
                gravity = Gravity.CENTER
                setTextColor(if (night) Color.rgb(190, 205, 255) else Color.rgb(70, 95, 145))
            }
            item.addView(symbol, LinearLayout.LayoutParams(dp(38), -1))
            val title = TextView(this).apply {
                text = label
                textSize = 15f
                setTextColor(textColor)
                setPadding(dp(7), 0, 0, 0)
                maxLines = 2
                gravity = Gravity.CENTER_VERTICAL
            }
            item.addView(title, LinearLayout.LayoutParams(0, -1, 1f))
            return item
        }
        fun addPair(left: Pair<String, () -> Unit>, right: Pair<String, () -> Unit>) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val rowHeight = dp(54)
            row.addView(tile(left.first, left.second), LinearLayout.LayoutParams(0, rowHeight, 1f).apply {
                setMargins(0, 0, dp(4), dp(6))
            })
            row.addView(tile(right.first, right.second), LinearLayout.LayoutParams(0, rowHeight, 1f).apply {
                setMargins(dp(4), 0, 0, dp(6))
            })
            content.addView(row)
        }

        addPair("Tab baru" to { createTab(homeUrl) }, "Daftar tab" to { showTabsDialog() })
        addPair("Bookmark" to { showBookmarks() }, "Riwayat" to { showHistory() })
        addPair("Download" to { showDownloads() }, "Cari halaman" to { findInPage() })
        addPair("Mode desktop" to { toggleDesktopSite() }, "Muat ulang" to { activeTab?.view?.reload() })
        addPair("Beranda" to { activeTab?.view?.let { loadHome(it) } }, "Kembali" to {
            activeTab?.view?.let { if (it.canGoBack()) it.goBack() }
        })
        addPair("Terjemahkan halaman" to { translateCurrentPage() }, "Hapus data" to { clearBrowsingData() })
        addPair("Mode mesin web" to { showWebEngineModeDialog() }, "Info browser" to { showWebEngineInfo() })
        addPair("Audio latar" to { showBackgroundAudioDialog() }, "Picture-in-Picture" to { enterPictureInPicture() })

        val nightRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(12), 0)
            background = GradientDrawable().apply {
                setColor(tileBg)
                cornerRadius = dp(13).toFloat()
            }
        }
        val nightLabel = TextView(this).apply {
            text = "☾   Mode malam"
            textSize = 15f
            setTextColor(textColor)
        }
        nightRow.addView(nightLabel, LinearLayout.LayoutParams(0, dp(54), 1f))
        val nightSwitch = Switch(this).apply {
            isChecked = night
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("night_mode", checked).apply()
                applyThemeToTabs()
                menuDialog.dismiss()
                Toast.makeText(this@MainActivity,
                    if (checked) "Mode malam aktif" else "Mode terang aktif",
                    Toast.LENGTH_SHORT).show()
            }
        }
        nightRow.addView(nightSwitch)
        content.addView(nightRow)

        val scroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            addView(content, android.view.ViewGroup.LayoutParams(-1, -2))
        }
        panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val footer = TextView(this).apply {
            text = "Privasi  •  Bantuan  •  Pengaturan"
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(12), dp(4), dp(2))
            setTextColor(if (night) Color.LTGRAY else Color.DKGRAY)
        }
        panel.addView(footer, LinearLayout.LayoutParams(-1, dp(34)))

        menuDialog = AlertDialog.Builder(this).setView(panel).create()
        close.setOnClickListener { menuDialog.dismiss() }
        menuDialog.setOnShowListener {
            val width = (resources.displayMetrics.widthPixels * 0.94f).toInt()
            val maxHeight = (resources.displayMetrics.heightPixels * 0.78f).toInt()
            menuDialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
            menuDialog.window?.setLayout(width, maxHeight)
        }
        menuDialog.show()
        menuDialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        menuDialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.94f).toInt(),
            (resources.displayMetrics.heightPixels * 0.78f).toInt()
        )
    }

    private fun translateCurrentPage() {
        val web = activeTab?.view ?: return
        val currentUrl = web.url.orEmpty()
        if (currentUrl.isBlank() || currentUrl.startsWith("https://saku.local/")) {
            Toast.makeText(this, "Buka halaman web terlebih dahulu untuk diterjemahkan.", Toast.LENGTH_SHORT).show()
            return
        }
        val translateUrl = "https://translate.google.com/translate?sl=auto&tl=id&u=${Uri.encode(currentUrl)}"
        web.loadUrl(translateUrl)
    }

    private lateinit var menuDialog: AlertDialog

    private fun isNightMode(): Boolean = prefs.getBoolean("night_mode", false)

    private fun applyThemeToTabs() {
        val night = isNightMode()
        tabs.forEach { tab ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tab.view.settings.forceDark = if (night) {
                    android.webkit.WebSettings.FORCE_DARK_ON
                } else {
                    android.webkit.WebSettings.FORCE_DARK_OFF
                }
            }
            if (tab.view.url?.startsWith("https://saku.local/") == true) {
                loadHome(tab.view)
            } else {
                tab.view.reload()
            }
        }
    }

    private fun showTabsDialog() {
        if (tabs.isEmpty()) return
        val labels = tabs.mapIndexed { index, tab ->
            "${index + 1}. ${tab.title}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Daftar tab")
            .setItems(labels) { _, which -> switchTab(tabs[which].id) }
            .setPositiveButton("Tab baru") { _, _ -> createTab(homeUrl) }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun findInPage() {
        val field = EditText(this).apply {
            hint = "Teks yang ingin dicari"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Cari di halaman")
            .setView(field)
            .setPositiveButton("Cari") { _, _ ->
                activeTab?.view?.findAllAsync(field.text.toString())
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun toggleDesktopSite() {
        val web = activeTab?.view ?: return
        val desktopKey = "desktop_${activeTabId}"
        val desktop = !prefs.getBoolean(desktopKey, false)
        prefs.edit().putBoolean(desktopKey, desktop).apply()
        web.settings.userAgentString = if (desktop) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        } else {
            WebView(this).settings.userAgentString
        }
        web.settings.useWideViewPort = true
        web.settings.loadWithOverviewMode = desktop
        web.reload()
        Toast.makeText(this, if (desktop) "Mode desktop aktif" else "Mode mobile aktif", Toast.LENGTH_SHORT).show()
    }

    private fun clearBrowsingData() {
        AlertDialog.Builder(this)
            .setTitle("Hapus data penjelajahan")
            .setMessage("Hapus cache, cookie, dan riwayat WebView?")
            .setPositiveButton("Hapus") { _, _ ->
                tabs.forEach {
                    it.view.clearCache(true)
                    it.view.clearHistory()
                    it.view.clearFormData()
                }
                val cookieManager = CookieManager.getInstance()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    cookieManager.removeAllCookies(null)
                    cookieManager.flush()
                } else {
                    @Suppress("DEPRECATION")
                    cookieManager.removeAllCookie()
                }
                Toast.makeText(this, "Data penjelajahan dihapus", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showHistory() {
        val history = activeTab?.view?.copyBackForwardList() ?: return
        if (history.size == 0) {
            Toast.makeText(this, "Riwayat tab ini masih kosong", Toast.LENGTH_SHORT).show()
            return
        }
        val entries = (0 until history.size).map { history.getItemAtIndex(it) }
        AlertDialog.Builder(this)
            .setTitle("Riwayat tab")
            .setItems(entries.map { it.title ?: it.url }.toTypedArray()) { _, which ->
                activeTab?.view?.loadUrl(entries[which].url)
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun loadHome(web: WebView) {
        val html = if (isNightMode()) HOME_HTML.replace("<body>", "<body class='dark'>") else HOME_HTML
        web.loadDataWithBaseURL("https://saku.local/", html, "text/html", "UTF-8", null)
    }

    private fun isModernWebMode(): Boolean = prefs.getBoolean("modern_web_mode", true)

    // 0 = always, 1 = off, 2 = only with headphones or external audio.
    private fun backgroundAudioMode(): Int = prefs.getInt("background_audio_mode", 0)

    private fun showBackgroundAudioDialog() {
        val choices = arrayOf("Selalu aktif", "Nonaktif", "Headphone / speaker eksternal")
        AlertDialog.Builder(this)
            .setTitle("Putar audio di latar belakang")
            .setSingleChoiceItems(choices, backgroundAudioMode()) { dialog, which ->
                prefs.edit().putInt("background_audio_mode", which).apply()
                dialog.dismiss()
                Toast.makeText(this, "Pengaturan audio latar disimpan", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    @Suppress("DEPRECATION")
    private fun hasExternalAudioRoute(): Boolean {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audio.isWiredHeadsetOn || audio.isBluetoothA2dpOn) return true
        if (Build.VERSION.SDK_INT >= 23) {
            return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
                device.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    device.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    device.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET
            }
        }
        return false
    }

    private fun shouldKeepBackgroundAudio(): Boolean = when (backgroundAudioMode()) {
        1 -> false
        2 -> hasExternalAudioRoute()
        else -> true
    }

    private fun enterPictureInPicture() {
        if (Build.VERSION.SDK_INT < 26) {
            Toast.makeText(this, "Picture-in-Picture memerlukan Android 8.0 atau lebih baru.", Toast.LENGTH_LONG).show()
            return
        }
        if (isInPictureInPictureMode) return
        try {
            val params = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        } catch (e: Exception) {
            Toast.makeText(this, "PiP tidak dapat dibuka pada perangkat ini: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onPause() {
        if (shouldKeepBackgroundAudio()) {
            tabs.forEach { it.view.onResume() }
        } else {
            tabs.forEach { it.view.onPause() }
        }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        tabs.forEach { it.view.onResume() }
    }


    private fun showWebEngineModeDialog() {
        val choices = arrayOf(
            "Otomatis — gunakan Android System WebView",
            "Kompatibilitas — gunakan pengaturan mobile standar"
        )
        val selected = if (isModernWebMode()) 0 else 1
        AlertDialog.Builder(this)
            .setTitle("Mode mesin web")
            .setSingleChoiceItems(choices, selected) { dialog, which ->
                val modern = which == 0
                prefs.edit().putBoolean("modern_web_mode", modern).apply()
                tabs.forEach { tab ->
                    configureWebEngineSettings(tab.view, modern)
                    tab.view.reload()
                }
                dialog.dismiss()
                Toast.makeText(this,
                    if (modern) "Mode otomatis WebView sistem aktif" else "Mode kompatibilitas aktif",
                    Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun showWebEngineInfo() {
        val provider = if (Build.VERSION.SDK_INT >= 26) {
            try { WebView.getCurrentWebViewPackage()?.let { "${it.packageName} (${it.versionName})" } ?: "Provider sistem tidak diketahui" }
            catch (_: Exception) { "Provider sistem tidak dapat dibaca" }
        } else {
            "Disediakan oleh Android. Versi provider bergantung pada pembaruan sistem perangkat."
        }
        val support = if (Build.VERSION.SDK_INT <= 19) {
            "Perangkat Android lama menggunakan WebView lama. Situs modern tertentu dapat tidak didukung meskipun aplikasi diperbarui."
        } else {
            "Saku Browser memakai provider Android System WebView yang tersedia di perangkat. Perbarui Android System WebView melalui toko aplikasi atau pembaruan sistem jika tersedia."
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Informasi mesin web")
            .setMessage("Android API: ${Build.VERSION.SDK_INT}\nWebView sistem: $provider\n\nMesin WebView tidak dibundel di dalam APK. Android otomatis memakai provider WebView yang dipasang oleh sistem perangkat. Mode otomatis hanya memakai provider tersebut; aplikasi tidak dapat mengganti mesin WebView Android 4.2 dengan Chromium terbaru.\n\n$support")
            .setPositiveButton("OK", null)
        if (Build.VERSION.SDK_INT >= 21) {
            dialog.setNeutralButton("Periksa pembaruan") { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.webview")))
                } catch (_: Exception) {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.webview")))
                    } catch (_: Exception) {
                        Toast.makeText(this, "Toko aplikasi tidak tersedia pada perangkat ini.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun configureWebEngineSettings(web: WebView, modern: Boolean) {
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.databaseEnabled = true
        web.settings.loadsImagesAutomatically = true
        web.settings.useWideViewPort = true
        web.settings.loadWithOverviewMode = true
        web.settings.javaScriptCanOpenWindowsAutomatically = true
        web.settings.setSupportMultipleWindows(false)
        web.settings.mediaPlaybackRequiresUserGesture = !modern
        web.settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
        if (Build.VERSION.SDK_INT >= 21) {
            web.settings.mixedContentMode = if (modern) {
                android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            } else {
                android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
        }
        if (Build.VERSION.SDK_INT >= 26) {
            web.settings.safeBrowsingEnabled = true
        }
    }

    private fun configureWebView(tab: BrowserTab) {
        val web = tab.view
        configureWebEngineSettings(web, isModernWebMode())
        web.settings.setSupportZoom(true)
        web.settings.builtInZoomControls = true
        web.settings.displayZoomControls = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            web.settings.forceDark = if (isNightMode()) {
                android.webkit.WebSettings.FORCE_DARK_ON
            } else {
                android.webkit.WebSettings.FORCE_DARK_OFF
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                if (activeTabId == tab.id) {
                    address.setText(if (url?.startsWith("https://saku.local/") == true) "" else (url ?: ""))
                    progress.visibility = View.VISIBLE
                    progress.progress = 5
                }
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                if (activeTabId == tab.id) {
                    address.setText(if (url?.startsWith("https://saku.local/") == true) "" else (url ?: ""))
                    progress.visibility = View.GONE
                }
            }

            @Suppress("DEPRECATION")
            override fun onReceivedError(
                view: WebView?,
                errorCode: Int,
                description: String?,
                failingUrl: String?
            ) {
                if (activeTabId == tab.id && failingUrl?.startsWith("http") == true) {
                    progress.visibility = View.GONE
                    showWebLoadError(failingUrl, description ?: "Kesalahan jaringan ($errorCode).")
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler,
                error: SslError
            ) {
                handler.cancel()
                if (activeTabId == tab.id) {
                    progress.visibility = View.GONE
                    showWebLoadError(
                        error.url ?: view?.url ?: "Halaman HTTPS",
                        "Sertifikat keamanan situs tidak dapat diverifikasi. Periksa tanggal dan waktu perangkat. Koneksi tidak dilanjutkan demi keamanan."
                    )
                }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, value: Int) {
                if (activeTabId == tab.id) {
                    progress.progress = value
                    progress.visibility = if (value >= 100) View.GONE else View.VISIBLE
                }
            }
            override fun onReceivedTitle(view: WebView?, title: String?) {
                tab.title = title?.take(28)?.ifBlank { "Tab baru" } ?: "Tab baru"
                refreshTabStrip()
            }
        }
        web.setOnLongClickListener {
            val hit = web.hitTestResult
            val mediaType = hit.type
            val mediaUrl = hit.extra
            val isImage = mediaType == WebView.HitTestResult.IMAGE_TYPE ||
                mediaType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE ||
                mediaType == WebView.HitTestResult.IMAGE_ANCHOR_TYPE
            // Android WebView HitTestResult has no VIDEO_TYPE constants.
            // Detect common direct video-file links through the supported anchor type instead.
            val videoUrl = mediaUrl?.substringBefore("#")?.lowercase(Locale.US).orEmpty()
            val isVideo = mediaType == WebView.HitTestResult.SRC_ANCHOR_TYPE &&
                Regex("""\.(mp4|webm|m4v|3gp|mov)(\?.*)?$""").containsMatchIn(videoUrl)
            if ((isImage || isVideo) && !mediaUrl.isNullOrBlank()) {
                val safeUrl = mediaUrl.substringBefore("#")
                val scheme = Uri.parse(safeUrl).scheme?.lowercase(Locale.US)
                if (scheme == "http" || scheme == "https") {
                    val kind = if (isImage) "gambar" else "video"
                    AlertDialog.Builder(this)
                        .setTitle("Unduh $kind?")
                        .setMessage("Simpan $kind ini ke folder Download?")
                        .setPositiveButton("Download") { _, _ ->
                            startDownload(safeUrl, web.settings.userAgentString, "", if (isImage) "image/*" else "video/*")
                        }
                        .setNeutralButton("Buka") { _, _ -> web.loadUrl(safeUrl) }
                        .setNegativeButton("Batal", null)
                        .show()
                } else {
                    Toast.makeText(this, "Media ini tidak menyediakan tautan unduhan langsung.", Toast.LENGTH_SHORT).show()
                }
                true
            } else {
                false
            }
        }
        web.setDownloadListener(DownloadListener { url, userAgent, disposition, mimeType, _ ->
            startDownload(url, userAgent, disposition, mimeType)
        })
    }

    private fun showWebLoadError(url: String, reason: String) {
        if (isFinishing) return
        val compatibilityNote = if (Build.VERSION.SDK_INT <= 19) {
            "Perangkat ini memakai mesin WebView lama. Situs modern seperti Google mungkin memerlukan mesin browser yang lebih baru. Jika tersedia, coba buka dengan browser lain yang terpasang."
        } else {
            "Periksa koneksi internet, tanggal dan waktu perangkat, lalu coba lagi. Pastikan Android System WebView diperbarui melalui pembaruan sistem yang tersedia."
        }
        AlertDialog.Builder(this)
            .setTitle("Halaman tidak dapat dibuka")
            .setMessage("$reason\n\n$compatibilityNote")
            .setPositiveButton("Coba lagi") { _, _ ->
                activeTab?.view?.loadUrl(url)
            }
            .setNeutralButton("Browser lain") { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: Exception) {
                    Toast.makeText(this, "Tidak ada browser lain yang dapat membuka halaman ini.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun switchTab(id: Int) {
        val selected = tabs.firstOrNull { it.id == id } ?: return
        activeTabId = id
        (selected.view.parent as? android.view.ViewGroup)?.removeView(selected.view)
        webContainer.removeAllViews()
        webContainer.addView(selected.view, FrameLayout.LayoutParams(-1, -1))
        address.setText(if (selected.view.url?.startsWith("https://saku.local/") == true) "" else (selected.view.url ?: ""))
        refreshTabStrip()
    }

    private fun closeTab(id: Int) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        val wasActive = activeTabId == id
        tabs[index].view.stopLoading()
        tabs[index].view.destroy()
        tabs.removeAt(index)
        if (tabs.isEmpty()) {
            createTab(homeUrl)
        } else if (wasActive) {
            switchTab(tabs[(index - 1).coerceAtLeast(0)].id)
        } else refreshTabStrip()
    }

    private fun refreshTabStrip() {
        tabStrip.removeAllViews()
        tabs.forEach { tab ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(4, 0, 4, 0)
                setBackgroundColor(if (tab.id == activeTabId) Color.WHITE else Color.rgb(225, 231, 240))
            }
            val title = TextView(this).apply {
                text = tab.title
                textSize = 12f
                maxWidth = 150
                setPadding(8, 8, 4, 8)
                setOnClickListener { switchTab(tab.id) }
            }
            val close = TextView(this).apply {
                text = " × "
                textSize = 16f
                setOnClickListener { closeTab(tab.id) }
            }
            item.addView(title)
            item.addView(close)
            tabStrip.addView(item, LinearLayout.LayoutParams(-2, 42).apply { setMargins(3, 2, 3, 2) })
        }
        val add = TextView(this).apply {
            text = "  +  "
            textSize = 18f
            gravity = Gravity.CENTER
            setOnClickListener { createTab(homeUrl) }
        }
        tabStrip.addView(add, LinearLayout.LayoutParams(-2, 42))
    }

    private fun navigate(raw: String) {
        val input = raw.trim()
        if (input.isEmpty()) return
        val target = when {
            input.startsWith("https://") || input.startsWith("http://") -> input
            input.contains(" ") || !input.contains(".") ->
                "https://www.google.com/search?q=" + Uri.encode(input)
            else -> "https://$input"
        }
        activeTab?.view?.loadUrl(target)
    }

    private fun readBookmarks(): MutableList<Bookmark> {
        val result = mutableListOf<Bookmark>()
        val json = prefs.getString("bookmarks", "[]") ?: "[]"
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                result.add(Bookmark(item.optString("title", "Situs"), item.optString("url", "")))
            }
        } catch (_: Exception) { }
        return result
    }

    private fun saveBookmarks(items: List<Bookmark>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("title", item.title).put("url", item.url))
        }
        prefs.edit().putString("bookmarks", array.toString()).apply()
    }

    private fun addBookmark() {
        val web = activeTab?.view ?: return
        val url = web.url ?: return
        val title = web.title?.ifBlank { url } ?: url
        val items = readBookmarks()
        if (items.any { it.url == url }) {
            Toast.makeText(this, "Bookmark sudah tersimpan", Toast.LENGTH_SHORT).show()
            return
        }
        items.add(Bookmark(title, url))
        saveBookmarks(items)
        Toast.makeText(this, "Bookmark disimpan", Toast.LENGTH_SHORT).show()
    }

    private fun showBookmarks() {
        val items = readBookmarks()
        if (items.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Bookmark")
                .setMessage("Belum ada situs tersimpan. Tekan ★ untuk menyimpan halaman.")
                .setPositiveButton("OK", null).show()
            return
        }
        val labels = items.map { it.title }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Bookmark")
            .setItems(labels) { _, which -> activeTab?.view?.loadUrl(items[which].url) }
            .setNeutralButton("Kelola") { _, _ -> manageBookmarks(items) }
            .setNegativeButton("Tutup", null).show()
    }

    private fun manageBookmarks(items: List<Bookmark>) {
        if (items.isEmpty()) return
        AlertDialog.Builder(this).setTitle("Hapus bookmark")
            .setItems(items.map { "Hapus: " + it.title }.toTypedArray()) { _, which ->
                val updated = items.toMutableList()
                updated.removeAt(which)
                saveBookmarks(updated)
                Toast.makeText(this, "Bookmark dihapus", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Batal", null).show()
    }

    private fun startDownload(url: String, userAgent: String, disposition: String, mimeType: String) {
        try {
            val fileName = URLUtil.guessFileName(url, disposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(fileName)
                setDescription("Mengunduh melalui Saku Browser")
                setMimeType(mimeType)
                addRequestHeader("User-Agent", userAgent)
                CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("Cookie", it) }
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(false)
            }
            val id = downloads.enqueue(request)
            Toast.makeText(this, "Download dimulai (#$id)", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal memulai download: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private data class DownloadRow(val id: Long, val title: String, val status: Int, val downloaded: Long, val total: Long)

    private fun getDownloadRows(): List<DownloadRow> {
        val rows = mutableListOf<DownloadRow>()
        val cursor = downloads.query(DownloadManager.Query())
        cursor?.use {
            while (it.moveToNext()) {
                fun number(column: String): Long {
                    val index = it.getColumnIndex(column)
                    return if (index >= 0) it.getLong(index) else 0L
                }
                val titleIndex = it.getColumnIndex(DownloadManager.COLUMN_TITLE)
                val title = if (titleIndex >= 0) it.getString(titleIndex) ?: "File" else "File"
                rows.add(DownloadRow(number(DownloadManager.COLUMN_ID), title,
                    number(DownloadManager.COLUMN_STATUS).toInt(),
                    number(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR),
                    number(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)))
            }
        }
        return rows
    }

    private fun downloadStatus(row: DownloadRow): String {
        val state = when (row.status) {
            DownloadManager.STATUS_SUCCESSFUL -> "Selesai"
            DownloadManager.STATUS_RUNNING -> "Berjalan"
            DownloadManager.STATUS_PENDING -> "Menunggu"
            DownloadManager.STATUS_PAUSED -> "Dijeda"
            DownloadManager.STATUS_FAILED -> "Gagal"
            else -> "Tidak diketahui"
        }
        val size = if (row.total > 0) {
            val percent = (row.downloaded * 100 / row.total).coerceIn(0, 100)
            "$percent% • ${formatBytes(row.downloaded)} / ${formatBytes(row.total)}"
        } else formatBytes(row.downloaded)
        return "$state • $size"
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        return String.format(Locale.US, "%.1f MB", kb / 1024)
    }

    private fun showDownloads() {
        val rows = getDownloadRows()
        if (rows.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Download manager")
                .setMessage("Belum ada file yang diunduh.")
                .setPositiveButton("OK", null).show()
            return
        }
        val labels = rows.map { "${it.title}\n${downloadStatus(it)}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Download manager")
            .setItems(labels) { _, which -> showDownloadActions(rows[which]) }
            .setNeutralButton("Muat ulang", null)
            .setNegativeButton("Tutup", null).show()
    }

    private fun showDownloadActions(row: DownloadRow) {
        val options = mutableListOf<String>()
        if (row.status == DownloadManager.STATUS_SUCCESSFUL) options.add("Buka file")
        if (row.status == DownloadManager.STATUS_RUNNING || row.status == DownloadManager.STATUS_PENDING ||
            row.status == DownloadManager.STATUS_PAUSED) options.add("Batalkan download")
        options.add("Hapus dari daftar")
        AlertDialog.Builder(this).setTitle(row.title).setItems(options.toTypedArray()) { _, which ->
            when (options[which]) {
                "Buka file" -> {
                    try { startActivity(downloads.getUriForDownloadedFile(row.id)?.let {
                        Intent(Intent.ACTION_VIEW).setDataAndType(it, contentResolver.getType(it))
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } ?: Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) } catch (_: Exception) {
                        Toast.makeText(this, "Tidak ada aplikasi untuk membuka file", Toast.LENGTH_SHORT).show()
                    }
                }
                "Batalkan download" -> { downloads.remove(row.id); showDownloads() }
                "Hapus dari daftar" -> { downloads.remove(row.id); showDownloads() }
            }
        }.setNegativeButton("Tutup", null).show()
    }

    @Deprecated("Deprecated in Android 13; retained for compatibility")
    override fun onBackPressed() {
        val web = activeTab?.view
        if (web != null && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        tabs.forEach { it.view.stopLoading(); it.view.destroy() }
        tabs.clear()
        super.onDestroy()
    }

    companion object {
        private val HOME_HTML = """
<!doctype html><html lang="id"><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta charset="utf-8">
<style>
*{box-sizing:border-box}body{margin:0;background:#fff;color:#202124;font-family:Roboto,Arial,sans-serif}
body.dark{background:#12151b;color:#e8eaed}body.dark form{border-color:#50555e}body.dark input{color:#e8eaed}body.dark h3,body.dark a{color:#e8eaed}body.dark .ico{background:#292f39}body.dark .foot{color:#9aa0a6}
main{max-width:560px;margin:auto;padding:64px 22px 28px}.brand{text-align:center;font-size:34px;font-weight:700;letter-spacing:-1px;margin:25px 0 32px}
.brand b:nth-child(1){color:#4285f4}.brand b:nth-child(2){color:#ea4335}.brand b:nth-child(3){color:#fbbc05}.brand b:nth-child(4){color:#34a853}
form{display:flex;align-items:center;border:1px solid #dadce0;border-radius:28px;padding:0 16px;height:54px}
input{border:0;outline:0;flex:1;min-width:0;font-size:16px;background:transparent;color:#202124}button{border:0;background:transparent;font-size:22px;color:#5f6368}
h3{font-size:14px;font-weight:400;color:#5f6368;margin:34px 2px 18px}.grid{display:grid;grid-template-columns:repeat(4,1fr);gap:22px 8px}
a{text-decoration:none;color:#303134;text-align:center;font-size:12px}.ico{width:48px;height:48px;border-radius:17px;background:#f1f3f4;margin:0 auto 8px;display:flex;align-items:center;justify-content:center;font-size:21px;font-weight:600;color:#4285f4}
a:nth-child(2n) .ico{color:#ea4335}a:nth-child(3n) .ico{color:#0f9d58}.foot{text-align:center;color:#9aa0a6;font-size:12px;margin-top:38px}
</style></head><body><main>
<div class="brand"><b>S</b><b>a</b><b>k</b><b>u</b> Browser</div>
<form action="https://www.google.com/search" method="get"><input name="q" type="search" placeholder="Cari di web atau masukkan alamat"><button type="submit">⌕</button></form>
<h3>Akses cepat</h3><div class="grid">
<a href="https://www.google.com"><div class="ico">G</div>Google</a>
<a href="https://www.youtube.com"><div class="ico">▶</div>YouTube</a>
<a href="https://www.wikipedia.org"><div class="ico">W</div>Wikipedia</a>
<a href="https://www.facebook.com"><div class="ico">f</div>Facebook</a>
<a href="https://www.instagram.com"><div class="ico">◎</div>Instagram</a>
<a href="https://x.com"><div class="ico">𝕏</div>X</a>
<a href="https://news.google.com"><div class="ico">N</div>Berita</a>
<a href="https://www.bing.com"><div class="ico">B</div>Bing</a>
</div><div class="foot">Browser ringan • Sederhana • Dapat disesuaikan</div></main></body></html>
        """.trimIndent()
    }

}
