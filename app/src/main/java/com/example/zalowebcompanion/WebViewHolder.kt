package com.example.zalowebcompanion

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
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
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream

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

                // Keep soft keyboard open when Zalo replaces text emoticons (e.g. ":)") with emoji nodes
                try {
                    var activeEditable = null;
                    var lastTypingTime = 0;
                    var lastOutsideTapTime = 0;
                    var editObserver = null;

                    function isEditableEl(el) {
                        if (!el || el.nodeType !== 1) return false;
                        return el.id === 'richInput' || el.isContentEditable || el.getAttribute('contenteditable') === 'true';
                    }

                    function findEditableHost(node) {
                        var cur = node && node.nodeType === 3 ? node.parentElement : node;
                        while (cur && cur !== document.body) {
                            if (isEditableEl(cur)) return cur;
                            cur = cur.parentElement;
                        }
                        return null;
                    }

                    function ensureEditableFocusAndCaret() {
                        var target = (activeEditable && activeEditable.isConnected)
                            ? activeEditable
                            : document.querySelector('#richInput, [contenteditable="true"]');
                        if (!target) return;
                        if (Date.now() - lastOutsideTapTime < 350) return;
                        if (document.activeElement !== target) {
                            try { target.focus({ preventScroll: true }); } catch (err) {}
                        }
                        try {
                            var sel = window.getSelection();
                            if (sel && sel.rangeCount === 0) {
                                var range = document.createRange();
                                range.selectNodeContents(target);
                                range.collapse(false);
                                sel.addRange(range);
                            }
                        } catch (err) {}
                    }

                    window.__gianoRefocusInput = function() {
                        var target = (activeEditable && activeEditable.isConnected)
                            ? activeEditable
                            : document.querySelector('#richInput, [contenteditable="true"]');
                        if (!target) return false;
                        try { target.focus({ preventScroll: true }); } catch (err) {}
                        try {
                            var sel = window.getSelection();
                            if (sel) {
                                var range = document.createRange();
                                range.selectNodeContents(target);
                                range.collapse(false);
                                sel.removeAllRanges();
                                sel.addRange(range);
                            }
                        } catch (err) {}
                        return true;
                    };

                    var origBlur = HTMLElement.prototype.blur;
                    HTMLElement.prototype.blur = function() {
                        if (
                            this === activeEditable &&
                            (Date.now() - lastTypingTime < 600) &&
                            (Date.now() - lastOutsideTapTime > 350)
                        ) {
                            return;
                        }
                        return origBlur.apply(this, arguments);
                    };

                    function hasEmojiNode(node) {
                        if (!node || node.nodeType !== 1) return false;
                        var tag = node.tagName;
                        if (tag === 'IMG' || tag === 'SPAN') return true;
                        return Boolean(node.querySelector && node.querySelector('img, span'));
                    }

                    function attachEditObserver(el) {
                        if (editObserver) editObserver.disconnect();
                        if (!el || typeof MutationObserver === 'undefined') return;
                        editObserver = new MutationObserver(function(mutations) {
                            if (Date.now() - lastTypingTime > 700) return;
                            var insertedEmoji = false;
                            for (var i = 0; i < mutations.length; i++) {
                                var added = mutations[i].addedNodes;
                                for (var j = 0; j < added.length; j++) {
                                    if (hasEmojiNode(added[j])) {
                                        insertedEmoji = true;
                                        break;
                                    }
                                }
                                if (insertedEmoji) break;
                            }
                            if (insertedEmoji && window.ZaloBridge && window.ZaloBridge.onEmojiInsertedInInput) {
                                window.ZaloBridge.onEmojiInsertedInInput();
                            }
                            ensureEditableFocusAndCaret();
                        });
                        editObserver.observe(el, { childList: true, subtree: true });
                    }

                    document.addEventListener('pointerdown', function(e) {
                        var host = findEditableHost(e.target);
                        if (!host) {
                            lastOutsideTapTime = Date.now();
                        }
                    }, true);

                    document.addEventListener('focusin', function(e) {
                        var host = findEditableHost(e.target);
                        if (host) {
                            activeEditable = host;
                            attachEditObserver(host);
                        }
                    }, true);

                    ['beforeinput', 'input', 'keydown'].forEach(function(evtName) {
                        document.addEventListener(evtName, function(e) {
                            if (evtName === 'keydown' && e.key === 'Enter' && !e.shiftKey) return;
                            var host = findEditableHost(e.target);
                            if (host) {
                                activeEditable = host;
                                lastTypingTime = Date.now();
                            }
                        }, true);
                    });

                    document.addEventListener('focusout', function(e) {
                        if (
                            activeEditable &&
                            e.target === activeEditable &&
                            (Date.now() - lastTypingTime < 600) &&
                            (Date.now() - lastOutsideTapTime > 350)
                        ) {
                            ensureEditableFocusAndCaret();
                            requestAnimationFrame(ensureEditableFocusAndCaret);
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

    @Volatile
    var isAppInForeground: Boolean = false

    @Volatile
    var isInitialPageLoaded: Boolean = false

    @Volatile
    private var lastEmojiInsertTimestamp: Long = 0L

    var onLoadProgressChanged: ((Int) -> Unit)? = null
    var fileChooserHandler: ((ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean)? = null

    private var lastBadgeCount = 0
    private var lastNotifyTimestamp = 0L

    fun shouldKeepKeyboardOpenAfterEmoji(): Boolean {
        val elapsed = System.currentTimeMillis() - lastEmojiInsertTimestamp
        return elapsed in 0..1200L
    }

    fun restoreKeyboardFocus() {
        val wv = webView ?: return
        lastEmojiInsertTimestamp = 0L
        wv.postDelayed({
            if (!isAppInForeground) return@postDelayed
            wv.requestFocus()
            wv.evaluateJavascript("window.__gianoRefocusInput && window.__gianoRefocusInput();") {
                val imm = wv.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(wv, InputMethodManager.SHOW_IMPLICIT)
            }
        }, 60L)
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
                    return false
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
        fun onEmojiInsertedInInput() {
            lastEmojiInsertTimestamp = System.currentTimeMillis()
        }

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
