package com.example.zalowebcompanion

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.lang.ref.WeakReference

object WebViewHolder {
    private const val ZALO_WEB_URL = "https://chat.zalo.me/"
    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val BLOCKED_TRACKER_HOSTS = setOf(
        "google-analytics.com",
        "googletagmanager.com",
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "connect.facebook.net",
        "sentry.io",
        "sentry-cdn.com",
        "hotjar.com",
        "mixpanel.com",
        "amplitude.com",
        "segment.io",
        "clarity.ms"
    )

    private const val SPOOF_AND_NOTIFY_JS = """
        (function() {
            if (!window.__zaloWebSpoofed) {
                window.__zaloWebSpoofed = true;
                window.__gianoZoomFactor = 0.8;

                try {
                    Object.defineProperty(navigator, 'platform', {
                        get: function() { return 'Win32'; },
                        configurable: true
                    });
                    Object.defineProperty(navigator, 'maxTouchPoints', {
                        get: function() { return 0; },
                        configurable: true
                    });
                    Object.defineProperty(navigator, 'userAgentData', {
                        get: function() {
                            return {
                                brands: [
                                    { brand: 'Google Chrome', version: '131' },
                                    { brand: 'Chromium', version: '131' },
                                    { brand: 'Not_A Brand', version: '24' }
                                ],
                                mobile: false,
                                platform: 'Windows',
                                getHighEntropyValues: function(hints) {
                                    return Promise.resolve({
                                        platform: 'Windows',
                                        platformVersion: '15.0.0',
                                        architecture: 'x86',
                                        bitness: '64',
                                        model: '',
                                        uaFullVersion: '131.0.0.0',
                                        mobile: false
                                    });
                                }
                            };
                        },
                        configurable: true
                    });
                } catch (e) {}

                try {
                    function FakeNotification(title, options) {
                        this.title = title || 'Gia Nô';
                        this.body = (options && options.body) ? options.body : '';
                        this.onclick = null;
                        this.onclose = null;
                        this.onerror = null;
                        this.onshow = null;
                        try {
                            if (window.ZaloBridge) {
                                window.ZaloBridge.onWebNotification(String(this.title), String(this.body));
                            }
                        } catch (err) {}
                    }
                    FakeNotification.permission = 'granted';
                    FakeNotification.requestPermission = function(cb) {
                        if (typeof cb === 'function') cb('granted');
                        return Promise.resolve('granted');
                    };
                    FakeNotification.maxActions = 2;
                    window.Notification = FakeNotification;
                } catch (e) {}

                try {
                    var lastTitle = document.title;
                    setInterval(function() {
                        if (document.title !== lastTitle) {
                            var newTitle = document.title;
                            lastTitle = newTitle;
                            var match = /^\((\d+)\)/.exec(newTitle);
                            if (match && window.ZaloBridge) {
                                window.ZaloBridge.onTitleBadge(parseInt(match[1], 10), newTitle);
                            }
                        }
                    }, 2000);
                } catch (e) {}

                // Prevent Zalo Web from auto-converting typed emoticons (e.g. ":)") into emoji DOM nodes
                // so the Android soft keyboard never drops or flickers while typing.
                try {
                    var emoticonTailRe = /(^|\s)(:[\)\(DPpOo\*\/\|'3]|;[\)DPp]|=[\)\(D]|<3|B\)|8\))$/;
                    document.addEventListener('input', function(e) {
                        var target = e.target;
                        if (!target || (!target.isContentEditable && target.id !== 'richInput')) return;
                        var sel = window.getSelection();
                        if (!sel || !sel.isCollapsed || sel.rangeCount === 0) return;
                        var node = sel.anchorNode;
                        var offset = sel.anchorOffset;
                        if (!node || node.nodeType !== 3) return;
                        var val = node.nodeValue || '';

                        if (e.inputType === 'deleteContentBackward') {
                            if (offset > 0 && val.charAt(offset - 1) === '\u200B') {
                                node.nodeValue = val.slice(0, offset - 1) + val.slice(offset);
                                sel.collapse(node, offset - 1);
                            }
                            return;
                        }

                        if (offset < 2) return;
                        var before = val.slice(0, offset);
                        var m = emoticonTailRe.exec(before);
                        if (m) {
                            var insertPos = offset - 1;
                            node.nodeValue = val.slice(0, insertPos) + '\u200B' + val.slice(insertPos);
                            sel.collapse(node, offset + 1);
                        }
                    }, true);
                } catch (e) {}
            }

            function syncZoomBounds() {
                try {
                    if (location.hostname.indexOf('id.zalo.me') !== -1) return;
                    var z = window.__gianoZoomFactor || 0.8;
                    document.documentElement.style.zoom = String(z);
                    var ew = Math.round(window.innerWidth / z);
                    var eh = Math.round(window.innerHeight / z);
                    document.documentElement.style.setProperty('width', ew + 'px', 'important');
                    document.documentElement.style.setProperty('height', eh + 'px', 'important');
                    if (document.body) {
                        document.body.style.setProperty('width', ew + 'px', 'important');
                        document.body.style.setProperty('height', eh + 'px', 'important');
                    }
                    var detailEl = document.querySelector('main, .contact-pages.page-container');
                    if (detailEl) {
                        detailEl.style.setProperty('width', ew + 'px', 'important');
                        detailEl.style.setProperty('height', eh + 'px', 'important');
                    }
                } catch (e) {}
            }

            if (!window.__gianoResizeHooked) {
                window.__gianoResizeHooked = true;
                window.addEventListener('resize', syncZoomBounds);
            }

            window.__gianoExitChat = function() {
                var detailRoot = document.querySelector('main, .contact-pages.page-container');
                if (!detailRoot) return false;
                var btns = detailRoot.querySelectorAll('button, [role="button"], i, a');
                for (var i = 0; i < btns.length; i++) {
                    var r = btns[i].getBoundingClientRect();
                    if (r.width > 0 && r.left < 90 && r.top < 90) {
                        btns[i].click();
                        return true;
                    }
                }
                return false;
            };

            function fitLoginPage() {
                try {
                    var iw = window.innerWidth;
                    if (iw > 0 && iw < 520) {
                        var scale = Math.min(1.0, (iw - 12) / 500.0);
                        document.documentElement.style.zoom = scale.toFixed(3);
                        var ew = Math.round(iw / scale);
                        document.documentElement.style.setProperty('width', ew + 'px', 'important');
                        if (document.body) {
                            document.body.style.setProperty('width', ew + 'px', 'important');
                        }
                    }
                } catch (e) {}
            }

            function ensureViewportAndCss() {
                if (!document.head) return;

                var vp = document.querySelector('meta[name="viewport"]');
                if (!vp) {
                    vp = document.createElement('meta');
                    vp.name = 'viewport';
                    document.head.appendChild(vp);
                }
                vp.content = 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no';

                var isLoginPage = location.hostname.indexOf('id.zalo.me') !== -1;

                if (!document.getElementById('__giano_mobile_css')) {
                    var style = document.createElement('style');
                    style.id = '__giano_mobile_css';
                    if (isLoginPage) {
                        style.textContent = `
                            html, body {
                                margin: 0 !important;
                                padding: 0 !important;
                                overflow-x: hidden !important;
                                background-color: #E8F3FF !important;
                            }
                            .wrapper-page, .zLogin-layout {
                                margin-left: auto !important;
                                margin-right: auto !important;
                            }
                            ::-webkit-scrollbar {
                                width: 0px !important;
                                height: 0px !important;
                                display: none !important;
                            }
                        `;
                    } else {
                        style.textContent = `
                            *, *::before, *::after {
                                transition-duration: 0.01ms !important;
                                animation-duration: 0.01ms !important;
                                scroll-behavior: auto !important;
                            }
                            html, body {
                                margin: 0 !important;
                                padding: 0 !important;
                                overflow-x: hidden !important;
                                background-color: #18191D !important;
                                overscroll-behavior-y: contain !important;
                                -webkit-tap-highlight-color: transparent !important;
                            }
                            ::-webkit-scrollbar {
                                width: 0px !important;
                                height: 0px !important;
                                display: none !important;
                            }
                            nav#sidebarNav {
                                width: 100% !important;
                                max-width: 100% !important;
                                min-width: 0 !important;
                                z-index: 1 !important;
                            }
                            nav#sidebarNav > #main-tab {
                                width: 56px !important;
                                min-width: 56px !important;
                                max-width: 56px !important;
                                flex: 0 0 56px !important;
                            }
                            nav#sidebarNav > .flx-cell {
                                width: auto !important;
                                min-width: 0 !important;
                                max-width: none !important;
                                flex: 1 1 0% !important;
                            }
                            body:has(main, .contact-pages.page-container) nav#sidebarNav {
                                display: none !important;
                            }
                            main, .contact-pages.page-container {
                                position: fixed !important;
                                top: 0 !important;
                                left: 0 !important;
                                right: 0 !important;
                                bottom: 0 !important;
                                min-width: 0 !important;
                                max-width: none !important;
                                z-index: 10 !important;
                            }
                        `;
                    }
                    document.head.appendChild(style);
                }

                if (isLoginPage) {
                    setTimeout(fitLoginPage, 250);
                } else {
                    syncZoomBounds();
                    setTimeout(syncZoomBounds, 250);
                }
            }

            if (document.readyState === 'loading') {
                document.addEventListener('DOMContentLoaded', ensureViewportAndCss);
            } else {
                ensureViewportAndCss();
            }
        })();
    """

    @SuppressLint("StaticFieldLeak")
    private var webView: WebView? = null
    private var hostActivityRef: WeakReference<Activity>? = null

    @Volatile
    var isAppInForeground: Boolean = false

    @Volatile
    var isInitialPageLoaded: Boolean = false

    var onLoadProgressChanged: ((Int) -> Unit)? = null
    var fileChooserHandler: ((ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean)? = null

    private var lastBadgeCount = 0
    private var lastNotifyTimestamp = 0L
    private var lastExternalUrl: String? = null
    private var lastExternalLaunchTime = 0L

    private fun isBlockedStoreOrZaloDeepLink(url: String, uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme == "market" || scheme == "mimarket" || scheme == "zalo") {
            return true
        }
        if (scheme == "intent") {
            val lower = url.lowercase()
            if (lower.contains("com.zing.zalo") || lower.contains("com.xiaomi.market") || lower.contains("market://")) {
                return true
            }
        }
        val host = uri.host?.lowercase() ?: return false
        return host == "play.google.com" ||
            host == "apps.apple.com" ||
            host == "app.xiaomi.com" ||
            host == "global.app.mi.com" ||
            host == "app.mi.com" ||
            host == "m.app.mi.com" ||
            host == "market.xiaomi.com" ||
            host == "zhushou.xiaomi.com"
    }

    private fun openExternalUrl(fallbackContext: Context, url: String) {
        val uri = Uri.parse(url)
        val scheme = uri.scheme?.lowercase() ?: return
        if (scheme == "blob" || scheme == "data" || scheme == "javascript" || scheme == "about") {
            return
        }
        if (isBlockedStoreOrZaloDeepLink(url, uri)) {
            return
        }

        val now = System.currentTimeMillis()
        if (url == lastExternalUrl && (now - lastExternalLaunchTime) < 800L) {
            return
        }
        lastExternalUrl = url
        lastExternalLaunchTime = now

        val launchContext: Context = hostActivityRef?.get() ?: fallbackContext

        if (scheme == "intent") {
            try {
                val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val pkg = intent.`package`?.lowercase()
                if (pkg == "com.zing.zalo" || pkg == "com.xiaomi.market") {
                    return
                }
                launchContext.startActivity(intent)
                return
            } catch (_: Exception) {
                val fallbackUrl = try {
                    Intent.parseUri(url, Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url")
                } catch (_: Exception) {
                    null
                }
                if (!fallbackUrl.isNullOrBlank()) {
                    openInChromeOrBrowser(launchContext, Uri.parse(fallbackUrl))
                    return
                }
            }
            showToast(launchContext, "Không tìm thấy ứng dụng để mở liên kết")
            return
        }

        // 1. On Android 11+, try opening a native non-browser app directly (Facebook, TikTok, Drive, Excel, etc.)
        if ((scheme == "http" || scheme == "https") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val nativeAppIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
                }
                launchContext.startActivity(nativeAppIntent)
                return
            } catch (_: ActivityNotFoundException) {
                // No native app claims this URL; fall through to Chrome/browser
            } catch (_: Exception) {
                // Fall through to Chrome/browser
            }
        }

        // 2. Fallback: open in Chrome or default browser / scheme handler
        openInChromeOrBrowser(launchContext, uri)
    }

    private fun openInChromeOrBrowser(context: Context, uri: Uri) {
        val scheme = uri.scheme?.lowercase()
        if (scheme == "http" || scheme == "https") {
            try {
                val chromeIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage("com.android.chrome")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chromeIntent)
                return
            } catch (_: ActivityNotFoundException) {
                // Chrome not installed; try any default handler
            } catch (_: Exception) {
            }
        }

        try {
            val genericIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(genericIntent)
        } catch (_: Exception) {
            showToast(context, "Không tìm thấy ứng dụng để mở liên kết")
        }
    }

    private fun showToast(context: Context, msg: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreate(context: Context): WebView {
        webView?.let { return it }

        val appContext = context.applicationContext
        val wv = WebView(appContext).apply {
            setBackgroundColor(0xFF18191D.toInt())
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                cacheMode = WebSettings.LOAD_DEFAULT
                userAgentString = DESKTOP_USER_AGENT
                useWideViewPort = true
                loadWithOverviewMode = false
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                allowFileAccess = true
                allowContentAccess = true
                javaScriptCanOpenWindowsAutomatically = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    offscreenPreRaster = false
                }
            }

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)

            addJavascriptInterface(ZaloJsBridge(appContext), "ZaloBridge")

            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(
                    this,
                    SPOOF_AND_NOTIFY_JS,
                    setOf("https://chat.zalo.me", "https://id.zalo.me")
                )
            }

            setDownloadListener { url, _, _, _, _ ->
                if (!url.isNullOrBlank()) {
                    openExternalUrl(appContext, url)
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val host = request?.url?.host?.lowercase()
                    if (host != null && BLOCKED_TRACKER_HOSTS.any { host == it || host.endsWith(".$it") }) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    view?.evaluateJavascript(SPOOF_AND_NOTIFY_JS, null)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    isInitialPageLoaded = true
                    view?.evaluateJavascript(SPOOF_AND_NOTIFY_JS, null)
                    CookieManager.getInstance().flush()
                    onLoadProgressChanged?.invoke(100)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val url = uri.toString()
                    val scheme = uri.scheme?.lowercase() ?: return false

                    if (scheme == "about" || scheme == "blob" || scheme == "data" || scheme == "javascript") {
                        return false
                    }

                    if (isBlockedStoreOrZaloDeepLink(url, uri)) {
                        return true
                    }

                    val currentHost = view?.url?.let { Uri.parse(it).host?.lowercase() }.orEmpty()
                    if (currentHost.contains("id.zalo.me")) {
                        // Never launch external apps during QR/login flow
                        return scheme != "http" && scheme != "https"
                    }

                    if (scheme != "http" && scheme != "https") {
                        openExternalUrl(appContext, url)
                        return true
                    }

                    if (!request.isForMainFrame) {
                        return false
                    }

                    val host = uri.host?.lowercase() ?: return false
                    val isInternalZaloHost =
                        host == "chat.zalo.me" ||
                        host == "id.zalo.me" ||
                        host == "zaloapp.com" ||
                        host.endsWith(".zaloapp.com") ||
                        (host.endsWith(".zalo.me") && (
                            host.startsWith("chat.") ||
                            host.startsWith("id.") ||
                            host.startsWith("login.") ||
                            host.startsWith("oauth.") ||
                            host.startsWith("sso.") ||
                            host.startsWith("auth.") ||
                            host.startsWith("accounts.")
                        ))

                    if (isInternalZaloHost) {
                        return false
                    }

                    openExternalUrl(appContext, url)
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    if (newProgress >= 95) {
                        isInitialPageLoaded = true
                    }
                    onLoadProgressChanged?.invoke(newProgress)
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    Handler(Looper.getMainLooper()).post {
                        request?.grant(request.resources)
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    if (filePathCallback == null) return false
                    val handler = fileChooserHandler
                    return if (handler != null) {
                        handler(filePathCallback, fileChooserParams)
                    } else {
                        filePathCallback.onReceiveValue(null)
                        false
                    }
                }
            }

            loadUrl(ZALO_WEB_URL)
        }

        webView = wv
        return wv
    }

    fun attachToContainer(container: ViewGroup, context: Context): WebView {
        if (context is Activity) {
            hostActivityRef = WeakReference(context)
        }
        val wv = getOrCreate(context)
        wv.onResume()
        if (wv.parent !== container) {
            (wv.parent as? ViewGroup)?.removeView(wv)
            container.addView(
                wv,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        return wv
    }

    fun detachFromContainer() {
        hostActivityRef = null
        val wv = webView ?: return
        wv.onPause()
        (wv.parent as? ViewGroup)?.removeView(wv)
    }

    fun reload() {
        isInitialPageLoaded = false
        webView?.reload()
    }

    fun handleBack(onNotHandled: () -> Unit) {
        val wv = webView
        if (wv == null) {
            onNotHandled()
            return
        }
        wv.evaluateJavascript("window.__gianoExitChat ? window.__gianoExitChat() : false;") { result ->
            if (result == "true") {
                return@evaluateJavascript
            }
            if (wv.canGoBack()) {
                wv.goBack()
            } else {
                onNotHandled()
            }
        }
    }

    private class ZaloJsBridge(private val appContext: Context) {
        @JavascriptInterface
        fun onWebNotification(title: String, body: String) {
            if (isAppInForeground) return
            lastNotifyTimestamp = System.currentTimeMillis()
            NotificationHelper.showMessageNotification(appContext, title, body)
        }

        @JavascriptInterface
        fun onTitleBadge(count: Int, fullTitle: String) {
            if (isAppInForeground) {
                lastBadgeCount = count
                return
            }
            val now = System.currentTimeMillis()
            if (count > lastBadgeCount && (now - lastNotifyTimestamp) > 2000L) {
                NotificationHelper.showMessageNotification(
                    appContext,
                    "Gia Nô ($count tin chưa đọc)",
                    "Mở ứng dụng để xem tin nhắn mới"
                )
            }
            lastBadgeCount = count
        }
    }
}
