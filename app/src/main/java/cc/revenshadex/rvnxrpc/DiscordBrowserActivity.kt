package cc.revenshadex.rvnxrpc

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SafeBrowsingResponse
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

/**
 * Official Discord website container.
 *
 * The WebView uses its normal Android WebView user agent. It does not spoof a PC
 * client or attempt to keep Discord's account gateway artificially active.
 * Cookies and DOM storage are left persistent so the user can remain signed in.
 */
class DiscordBrowserActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var connectionLabel: TextView
    private lateinit var progress: ProgressBar

    private val screenBackground = Color.rgb(8, 8, 10)
    private val panel = Color.rgb(25, 19, 25)
    private val accent = Color.rgb(174, 24, 67)
    private val muted = Color.rgb(177, 164, 177)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(screenBackground)
        }
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(panel)
        }
        val back = toolbarButton("BACK") { finish() }
        val title = TextView(this).apply {
            text = "RVNX  /  DISCORD WEB"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(dp(10), 0, dp(6), 0)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val reload = toolbarButton("RELOAD") { webView.reload() }
        toolbar.addView(back)
        toolbar.addView(title, LinearLayout.LayoutParams(0, dp(44), 1f))
        toolbar.addView(reload)
        root.addView(toolbar)

        connectionLabel = TextView(this).apply {
            text = "Opening official Discord website…"
            textSize = 12f
            setTextColor(muted)
            setPadding(dp(14), dp(7), dp(14), dp(7))
            setBackgroundColor(panel)
        }
        root.addView(connectionLabel)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(accent)
            indeterminateTintList = android.content.res.ColorStateList.valueOf(accent)
        }
        root.addView(progress, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(3)
        ))

        webView = WebView(this)
        configureWebView()
        root.addView(webView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)

        if (savedInstanceState == null) {
            webView.loadUrl(DISCORD_HOME)
        } else {
            webView.restoreState(savedInstanceState) ?: webView.loadUrl(DISCORD_HOME)
        }
    }

    @Suppress("SetJavaScriptEnabled")
    private fun configureWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
            safeBrowsingEnabled = true
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return true
                val host = uri.host?.lowercase().orEmpty()
                if (uri.scheme != "https" || !isDiscordHost(host)) {
                    Toast.makeText(
                        this@DiscordBrowserActivity,
                        "For safety, RVNX only navigates within Discord's official web domains.",
                        Toast.LENGTH_LONG
                    ).show()
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                connectionLabel.text = "Loading Discord…"
                progress.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                progress.visibility = View.GONE
                connectionLabel.text = if (url?.contains("/login") == true) {
                    "Discord login page · Sign in through the official website"
                } else {
                    "Discord website loaded · Your saved session will be available when you return"
                }
                // Commit newly issued login/session cookies promptly, not only when leaving the screen.
                CookieManager.getInstance().flush()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: android.webkit.WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    connectionLabel.text = "Page load failed · Check your internet connection"
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
            }
        }
    }

    private fun isDiscordHost(host: String): Boolean =
        host == "discord.com" || host.endsWith(".discord.com") ||
            host == "discordapp.com" || host.endsWith(".discordapp.com") ||
            host == "discordapp.net" || host.endsWith(".discordapp.net")

    private fun toolbarButton(text: String, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = 11f
            setTextColor(Color.WHITE)
            setOnClickListener { action() }
        }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) webView.onResume()
    }

    override fun onPause() {
        if (::webView.isInitialized) {
            webView.onPause()
            CookieManager.getInstance().flush()
        }
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::webView.isInitialized) webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            // Keep the signed-in website session across Activity destruction and app restarts.
            CookieManager.getInstance().flush()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val DISCORD_HOME = "https://discord.com/app"
    }
}