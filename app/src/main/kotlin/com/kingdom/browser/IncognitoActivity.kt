package com.kingdom.browser

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Dedicated process + WebView data directory. The profile is cleared before
 * each new session and again when the user closes the private window.
 */
class IncognitoActivity : Activity() {
    private var privateWebView: WebView? = null
    private var closing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            Toast.makeText(this, "এই Android সংস্করণে isolated Incognito সমর্থিত নয়", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        try {
            if (!dataDirectoryConfigured) {
                WebView.setDataDirectorySuffix("kingdom_incognito")
                dataDirectoryConfigured = true
            }
        } catch (_: IllegalStateException) {
            Toast.makeText(this, "Private WebView profile চালু করা যায়নি", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        // A previous process kill may have interrupted asynchronous cookie
        // deletion. Always wipe the private profile before exposing a new session.
        clearPrivateProfile(
            onComplete = {
                if (!isFinishing && !isDestroyed) createBrowserUi()
            },
            onFailure = {
                if (!isFinishing && !isDestroyed) {
                    closing = true
                    Toast.makeText(this, "Incognito data পরিষ্কার নিশ্চিত করা যায়নি। নিরাপত্তার জন্য Private Session চালু করা হয়নি।", Toast.LENGTH_LONG).show()
                    finishAndRemoveTask()
                }
            }
        )
    }

    private fun createBrowserUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(16, 17, 20))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        root.addView(TextView(this).apply {
            text = "Incognito • বন্ধ করলে এই সেশনের cookies, cache, history ও website storage পরিষ্কার হবে। Website বা network provider-এর কাছ থেকে activity গোপন হয় না।"
            setTextColor(Color.LTGRAY)
            textSize = 12f
            setPadding(dp(4), dp(2), dp(4), dp(8))
        }, LinearLayout.LayoutParams(-1, -2))

        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val address = EditText(this).apply {
            hint = "Website URL"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            isSaveEnabled = false
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setBackgroundColor(Color.rgb(35, 37, 43))
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, dp(48), 1f))
        val openButton = Button(this).apply { text = "Go" }
        addressRow.addView(openButton, LinearLayout.LayoutParams(dp(64), dp(48)))
        root.addView(addressRow, LinearLayout.LayoutParams(-1, -2))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = Button(this).apply { text = "‹" }
        val forward = Button(this).apply { text = "›" }
        val close = Button(this).apply { text = "Close" }
        actions.addView(back, LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(forward, LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(close, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(actions, LinearLayout.LayoutParams(-1, -2))

        val browser = WebView(this)
        privateWebView = browser
        browser.isSaveEnabled = false
        browser.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        browser.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(browser, false)
        }
        browser.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val target = request?.url ?: return true
                return when (BrowserNavigationPolicy.classify(target.toString())) {
                    NavigationDecision.INTERNAL_WEB -> false
                    NavigationDecision.EXTERNAL_HANDLER -> {
                        if (request.isForMainFrame) runCatching {
                            startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, target), "Open with"))
                        }.onFailure {
                            Toast.makeText(this@IncognitoActivity, "লিংকটি খোলার অ্যাপ পাওয়া যায়নি", Toast.LENGTH_SHORT).show()
                        }
                        true
                    }
                    NavigationDecision.BLOCK -> true
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (view === privateWebView && !url.isNullOrBlank()) address.setText(url)
            }
        }
        browser.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                request.deny()
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin.orEmpty(), false, false)
            }
        }
        browser.setDownloadListener(DownloadListener { _, _, _, _, _ ->
            Toast.makeText(this, "Incognito উইন্ডোতে ডাউনলোড বন্ধ রাখা হয়েছে", Toast.LENGTH_LONG).show()
        })
        root.addView(browser, LinearLayout.LayoutParams(-1, 0, 1f))

        val navigate = {
            val normalized = UrlValidator.normalize(address.text.toString())
            if (normalized == null) {
                Toast.makeText(this, "সঠিক HTTP বা HTTPS Website URL দিন", Toast.LENGTH_SHORT).show()
            } else {
                browser.loadUrl(normalized)
                (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                    ?.hideSoftInputFromWindow(address.windowToken, 0)
            }
        }
        openButton.setOnClickListener { navigate() }
        address.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO) {
                navigate()
                true
            } else false
        }
        back.setOnClickListener { if (browser.canGoBack()) browser.goBack() }
        forward.setOnClickListener { if (browser.canGoForward()) browser.goForward() }
        close.setOnClickListener { closePrivateWindow() }

        setContentView(root)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun clearPrivateProfile(
        onComplete: (() -> Unit)? = null,
        onFailure: (() -> Unit)? = null
    ) {
        val cookies = runCatching { CookieManager.getInstance() }.getOrNull()
        val handler = Handler(Looper.getMainLooper())
        val completed = java.util.concurrent.atomic.AtomicBoolean(false)
        var timeout: Runnable? = null
        fun finishCleanup(success: Boolean) {
            // CookieManager callbacks are not assumed to arrive on the UI thread.
            // Activity and WebView cleanup must always run on the main looper.
            if (Looper.myLooper() != Looper.getMainLooper()) {
                handler.post { finishCleanup(success) }
                return
            }
            if (!completed.compareAndSet(false, true)) return
            timeout?.let(handler::removeCallbacks)
            var cleanupSucceeded = success
            if (runCatching { cookies?.flush() }.isFailure) cleanupSucceeded = false
            // Never initialize a private session after any failed or timed-out
            // wipe. A late OEM callback is ignored by the atomic completion guard.
            if (!isFinishing && !isDestroyed) {
                if (runCatching {
                    val cacheView = privateWebView ?: WebView(this)
                    try {
                        cacheView.clearCache(true)
                        cacheView.clearHistory()
                        cacheView.clearFormData()
                    } finally {
                        if (cacheView !== privateWebView) cacheView.destroy()
                    }
                }.isFailure) cleanupSucceeded = false
            }
            if (runCatching { WebStorage.getInstance().deleteAllData() }.isFailure) {
                cleanupSucceeded = false
            }
            if (cleanupSucceeded) onComplete?.invoke() else onFailure?.invoke()
        }
        timeout = Runnable { finishCleanup(success = false) }

        if (cookies == null) {
            finishCleanup(success = false)
            return
        }
        // OEM WebView providers should complete this callback promptly. Fail
        // closed if they do not: do not expose a new private browsing session.
        handler.postDelayed(timeout!!, PRIVATE_CLEANUP_TIMEOUT_MS)
        runCatching {
            cookies.removeAllCookies { finishCleanup(success = true) }
        }.onFailure {
            finishCleanup(success = false)
        }
    }

    private fun closePrivateWindow() {
        if (closing) return
        closing = true
        privateWebView?.stopLoading()
        clearPrivateProfile(
            onComplete = {
                destroyPrivateWebView()
                if (!isFinishing && !isDestroyed) finishAndRemoveTask()
            },
            onFailure = {
                destroyPrivateWebView()
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(this, "Private data cleanup নিশ্চিত করা যায়নি। পরেরবার চালু হলে আবার পরিষ্কার করার চেষ্টা হবে।", Toast.LENGTH_LONG).show()
                    finishAndRemoveTask()
                }
            }
        )
    }

    private fun destroyPrivateWebView() {
        privateWebView?.let { browser ->
            runCatching {
                browser.stopLoading()
                browser.clearHistory()
                browser.clearCache(true)
                browser.clearFormData()
                browser.loadUrl("about:blank")
                browser.webChromeClient = null
                browser.webViewClient = WebViewClient()
                browser.setDownloadListener(null)
                (browser.parent as? ViewGroup)?.removeView(browser)
                browser.removeAllViews()
                browser.destroy()
            }
        }
        privateWebView = null
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        val browser = privateWebView
        if (browser?.canGoBack() == true) browser.goBack() else closePrivateWindow()
    }

    override fun onPause() {
        privateWebView?.let { browser -> runCatching { browser.onPause() } }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        privateWebView?.let { browser -> runCatching { browser.onResume() } }
    }

    override fun onDestroy() {
        // Configuration changes recreate this Activity. The replacement
        // Activity performs its own startup wipe; an asynchronous wipe from
        // the old instance could otherwise finish after the new session opens.
        if (!closing && !isChangingConfigurations && dataDirectoryConfigured) {
            clearPrivateProfile()
        }
        destroyPrivateWebView()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val PRIVATE_CLEANUP_TIMEOUT_MS = 8_000L
        private var dataDirectoryConfigured = false
    }
}
