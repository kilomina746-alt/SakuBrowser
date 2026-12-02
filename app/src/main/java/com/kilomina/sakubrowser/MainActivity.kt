package com.kilomina.sakubrowser

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var progress: ProgressBar
    private lateinit var downloads: DownloadManager
    private val prefs by lazy { getSharedPreferences("browser_settings", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        downloads = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        buildInterface()
        web.loadUrl("https://www.google.com")
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10, 10, 10, 6)
            setBackgroundColor(Color.rgb(246, 248, 252))
        }

        address = EditText(this).apply {
            hint = "Cari atau masukkan alamat"
            setSingleLine(true)
            textSize = 14f
            setPadding(14, 4, 14, 4)
            setBackgroundColor(Color.WHITE)
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_DONE) {
                    navigate(text.toString())
                    true
                } else false
            }
        }
        top.addView(address, LinearLayout.LayoutParams(0, 48, 1f))
        top.addView(makeButton("GO") { navigate(address.text.toString()) })
        root.addView(top)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
        }
        root.addView(progress, LinearLayout.LayoutParams(-1, 3))

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    address.setText(url ?: "")
                    this@MainActivity.progress.visibility = View.VISIBLE
                    this@MainActivity.progress.progress = 5
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    address.setText(url ?: "")
                    this@MainActivity.progress.visibility = View.GONE
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    this@MainActivity.progress.progress = newProgress
                    this@MainActivity.progress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
                }
            }

            setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                try {
                    val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                    val request = DownloadManager.Request(Uri.parse(url)).apply {
                        setTitle(fileName)
                        setDescription("Mengunduh melalui Saku Browser")
                        setMimeType(mimeType)
                        addRequestHeader("User-Agent", userAgent)
                        CookieManager.getInstance().getCookie(url)?.let {
                            addRequestHeader("Cookie", it)
                        }
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                        setAllowedOverMetered(true)
                        setAllowedOverRoaming(false)
                    }
                    val id = downloads.enqueue(request)
                    Toast.makeText(this@MainActivity, "Download dimulai (#$id)", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Gagal memulai download: ${e.message}", Toast.LENGTH_LONG).show()
                }
            })
        }
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(4, 6, 4, 6)
            setBackgroundColor(Color.rgb(246, 248, 252))
        }
        bottom.addView(makeButton("‹") { if (web.canGoBack()) web.goBack() })
        bottom.addView(makeButton("›") { if (web.canGoForward()) web.goForward() })
        bottom.addView(makeButton("⌂") { web.loadUrl("https://www.google.com") })
        bottom.addView(makeButton("↻") { web.reload() })
        bottom.addView(makeButton("↓") { showDownloads() })
        bottom.addView(makeButton("DNS") { showDnsDialog() })
        root.addView(bottom)
        setContentView(root)
    }

    private fun makeButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            setPadding(8, 2, 8, 2)
            setOnClickListener { action() }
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
        web.loadUrl(target)
    }

    private fun showDownloads() {
        val cursor = downloads.query(DownloadManager.Query())
        val rows = mutableListOf<String>()
        if (cursor != null) {
            val titleCol = cursor.getColumnIndex(DownloadManager.COLUMN_TITLE)
            val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val idCol = cursor.getColumnIndex(DownloadManager.COLUMN_ID)
            while (cursor.moveToNext()) {
                val title = if (titleCol >= 0) cursor.getString(titleCol) else "File"
                val status = if (statusCol >= 0) cursor.getInt(statusCol) else -1
                val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                val statusText = when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> "Selesai"
                    DownloadManager.STATUS_RUNNING -> "Berjalan"
                    DownloadManager.STATUS_PENDING -> "Menunggu"
                    DownloadManager.STATUS_PAUSED -> "Dijeda"
                    DownloadManager.STATUS_FAILED -> "Gagal"
                    else -> "Status tidak diketahui"
                }
                rows.add("$title — $statusText (ID $id)")
            }
            cursor.close()
        }
        val content = if (rows.isEmpty()) "Belum ada download." else rows.joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle("Download")
            .setMessage(content)
            .setPositiveButton("OK", null)
            .setNeutralButton("Buka folder Download") { _, _ ->
                try {
                    startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                } catch (_: Exception) {
                    Toast.makeText(this, "Buka folder Download dari aplikasi File", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun showDnsDialog() {
        val saved = prefs.getString("dns_host", "") ?: ""
        val field = EditText(this).apply {
            hint = "Contoh: dns.google"
            setText(saved)
            setSingleLine(true)
            setPadding(28, 18, 28, 18)
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 4, 20, 0)
            addView(field)
            addView(TextView(this@MainActivity).apply {
                text = "Android membatasi aplikasi pihak ketiga untuk mengubah DNS sistem secara diam-diam. Simpan nama host di sini, lalu buka pengaturan Private DNS dan masukkan host tersebut secara manual. Contoh: dns.google atau one.one.one.one."
                textSize = 13f
                setPadding(4, 14, 4, 4)
            })
        }
        AlertDialog.Builder(this)
            .setTitle("Pengaturan DNS")
            .setView(layout)
            .setPositiveButton("Simpan & buka pengaturan") { _, _ ->
                val host = field.text.toString().trim()
                prefs.edit().putString("dns_host", host).apply()
                try {
                    startActivity(Intent("android.settings.PRIVATE_DNS_SETTINGS"))
                } catch (_: Exception) {
                    Toast.makeText(this, "Buka Setelan Android > Jaringan > DNS Pribadi", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    @Deprecated("Deprecated in Android 13; retained for compatibility with older devices")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}
