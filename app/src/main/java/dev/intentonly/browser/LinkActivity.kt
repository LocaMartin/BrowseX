package dev.intentonly.browser

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

class LinkActivity : Activity() {
    private var webView: WebView? = null
    private var navigationPolicy: NavigationPolicy? = null
    private var sessionStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // No app chrome: webpage occupies the whole content area.
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN
        )
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val initialUri = intent?.data
        if (intent?.action != Intent.ACTION_VIEW || initialUri == null ||
            Origin.from(initialUri) == null
        ) {
            finish()
            return
        }

        navigationPolicy = NavigationPolicy(initialUri)
        createWebView()
        loadInitialUrl(initialUri)
    }

    private fun createWebView() {
        val view = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            isFocusable = true
            isFocusableInTouchMode = true

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true

                // No local-file or content-provider access from web content.
                allowFileAccess = false
                allowContentAccess = false
                allowFileAccessFromFileURLs = false
                allowUniversalAccessFromFileURLs = false

                // Avoid mixed-content downgrades and browser-like extras.
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = true
                cacheMode = WebSettings.LOAD_DEFAULT
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
            }

            webViewClient = StrictWebViewClient()
            webChromeClient = object : WebChromeClient() {
                // Do not create pop-up windows or additional browsing surfaces.
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: android.os.Message?
                ): Boolean = false
            }

            // Intentionally no DownloadListener, JS bridge, file chooser,
            // tab manager, address bar, search UI, or external-app launcher.
        }

        webView = view
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            // First-party login cookies persist; third-party cookies are denied.
            setAcceptThirdPartyCookies(view, false)
        }
        setContentView(view)
    }

    private fun loadInitialUrl(uri: Uri) {
        if (sessionStarted) return
        sessionStarted = true
        webView?.loadUrl(uri.toString())
    }

    private inner class StrictWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest
        ): Boolean {
            if (!request.isForMainFrame) return false
            val allowed = navigationPolicy?.allowsTopLevel(request.url) == true
            // Returning true cancels disallowed navigation. Never launch another app.
            return !allowed
        }

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest
        ): WebResourceResponse? {
            // shouldOverrideUrlLoading is not called for every navigation type
            // (notably POST). This is a second guard for main-frame requests.
            if (request.isForMainFrame &&
                navigationPolicy?.allowsTopLevel(request.url) != true
            ) {
                return blockedResponse()
            }
            return super.shouldInterceptRequest(view, request)
        }

        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
            super.onPageStarted(view, url, favicon)
            val uri = runCatching { Uri.parse(url) }.getOrNull() ?: run {
                view.stopLoading()
                return
            }
            if (navigationPolicy?.allowsTopLevel(uri) != true) {
                // A cross-origin redirect or navigation escaped the policy.
                // End the session rather than loading a data/about page that
                // could itself trigger another navigation callback.
                view.stopLoading()
                finish()
            }
        }

        private fun blockedResponse(): WebResourceResponse =
            WebResourceResponse(
                "text/plain",
                "UTF-8",
                403,
                "Navigation blocked",
                mapOf("Cache-Control" to "no-store"),
                ByteArrayInputStream("This destination is outside the allowed website.".toByteArray())
            )
    }

    override fun onBackPressed() {
        val view = webView
        if (view != null && view.canGoBack()) {
            val previous = runCatching { Uri.parse(view.copyBackForwardList().getItemAtIndex(
                view.copyBackForwardList().currentIndex - 1
            ).url) }.getOrNull()

            // Back navigation is subject to the same-origin rule.
            if (previous != null && navigationPolicy?.allowsTopLevel(previous) == true) {
                view.goBack()
                return
            }
        }
        finish()
    }

    override fun onPause() {
        webView?.onPause()
        // Flush cookies to persistent WebView storage; do not clear them.
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
    }

    override fun onDestroy() {
        webView?.apply {
            stopLoading()
            webChromeClient = null
            webViewClient = WebViewClient()
            removeAllViews()
            destroy()
        }
        webView = null
        super.onDestroy()
    }
}
