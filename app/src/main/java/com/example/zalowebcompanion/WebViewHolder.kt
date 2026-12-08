package com.example.zalowebcompanion

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

object WebViewHolder {
    private const val ZALO_WEB_URL = "https://chat.zalo.me/"
    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private const val SPOOF_AND_NOTIFY_JS = """
        (function() {
            if (!window.__zaloWebSpoofed) {
                window.__zaloWebSpoofed = true;
                window.__gianoZoomFactor = 1.0;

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
                    }, 1500);
                } catch (e) {}
            }

            function getZoomFactor() {
                return window.__gianoZoomFactor || 1.0;
            }

            function findContactsPair() {
                var nodes = document.querySelectorAll('div, span');
                var anchor = null;
                for (var i = 0; i < nodes.length; i++) {
                    var t = nodes[i].textContent;
                    if (t === 'Danh sách bạn bè' || t === 'Danh sách nhóm và cộng đồng') {
                        var r = nodes[i].getBoundingClientRect();
                        if (r.left < 180) {
                            anchor = nodes[i];
                            break;
                        }
                    }
                }
                if (!anchor) return null;

                var cur = anchor;
                while (cur && cur.parentElement && cur.parentElement !== document.body) {
                    var sib = cur.nextElementSibling;
                    if (sib) {
                        var cr = cur.getBoundingClientRect();
                        var sr = sib.getBoundingClientRect();
                        if (sr.left > cr.left + 50 && sr.height > 200) {
                            return { sb: cur, detail: sib };
                        }
                    }
                    cur = cur.parentElement;
                }
                return null;
            }

            function getActiveColumns() {
                var nav = document.querySelector('#main-tab');
                if (document.querySelector('#conversationListId')) {
                    var sb = document.querySelector('#sidebarNav');
                    var chatPane = document.querySelector('#chatViewContainer, main') || (sb ? sb.nextElementSibling : null);
                    return { nav: nav, sb: sb, detail: chatPane, isContacts: false };
                }
                var pair = findContactsPair();
                if (pair) {
                    return { nav: nav, sb: pair.sb, detail: pair.detail, isContacts: true };
                }
                var sbFallback = document.querySelector('#sidebarNav');
                var detailFallback = document.querySelector('#chatViewContainer, main') || (sbFallback ? sbFallback.nextElementSibling : null);
                return { nav: nav, sb: sbFallback, detail: detailFallback, isContacts: false };
            }

            function ensureBackButton() {
                if (!document.body || document.getElementById('__giano_back_btn')) return;
                var btn = document.createElement('button');
                btn.id = '__giano_back_btn';
                btn.innerHTML = '&#8592;';
                btn.setAttribute('aria-label', 'Quay lại');
                btn.addEventListener('click', function(e) {
                    e.stopPropagation();
                    exitChatMode();
                });
                document.body.appendChild(btn);
            }

            function enterChatMode() {
                if (!document.body) return;
                ensureBackButton();
                document.body.classList.add('__giano_in_chat');
                applyLayout();
            }

            function exitChatMode() {
                if (!document.body) return;
                document.body.classList.remove('__giano_in_chat');
                var active = document.activeElement;
                if (active && active.blur) active.blur();
                applyLayout();
            }

            window.__gianoExitChat = function() {
                if (document.body && document.body.classList.contains('__giano_in_chat')) {
                    exitChatMode();
                    return true;
                }
                return false;
            };

            function applyLayout() {
                try {
                    if (location.hostname.indexOf('id.zalo.me') !== -1) return;
                    var z = getZoomFactor();
                    var ew = Math.round(window.innerWidth / z);
                    var eh = Math.round(window.innerHeight / z);

                    if (z !== 1.0) {
                        document.documentElement.style.setProperty('width', ew + 'px', 'important');
                        document.documentElement.style.setProperty('height', eh + 'px', 'important');
                        if (document.body) {
                            document.body.style.setProperty('width', ew + 'px', 'important');
                            document.body.style.setProperty('height', eh + 'px', 'important');
                        }
                    } else {
                        document.documentElement.style.removeProperty('width');
                        document.documentElement.style.removeProperty('height');
                        if (document.body) {
                            document.body.style.removeProperty('width');
                            document.body.style.removeProperty('height');
                        }
                    }

                    var cols = getActiveColumns();
                    var nav = cols.nav;
                    var sb = cols.sb;
                    var chatPane = cols.detail;
                    var inChat = document.body && document.body.classList.contains('__giano_in_chat');

                    if (inChat) {
                        if (nav) nav.style.setProperty('display', 'none', 'important');
                        if (sb) sb.style.setProperty('display', 'none', 'important');
                        if (chatPane) {
                            chatPane.style.removeProperty('overflow');
                            chatPane.style.setProperty('width', '100%', 'important');
                            chatPane.style.setProperty('max-width', '100%', 'important');
                            chatPane.style.setProperty('min-width', '0', 'important');
                            chatPane.style.setProperty('flex', '1 1 100%', 'important');
                        }
                    } else {
                        if (nav) nav.style.removeProperty('display');
                        if (sb) {
                            sb.style.removeProperty('display');
                            sb.style.setProperty('flex', '1 1 0%', 'important');
                            sb.style.setProperty('width', 'auto', 'important');
                            sb.style.setProperty('max-width', 'none', 'important');
                            sb.style.setProperty('min-width', '0', 'important');
                        }
                        if (chatPane) {
                            chatPane.style.setProperty('width', '0px', 'important');
                            chatPane.style.setProperty('min-width', '0px', 'important');
                            chatPane.style.setProperty('max-width', '0px', 'important');
                            chatPane.style.setProperty('flex', '0 0 0px', 'important');
                            chatPane.style.setProperty('overflow', 'hidden', 'important');
                        }
                    }
                } catch (e) {}
            }

            window.__gianoApplyZoom = function(percent) {
                var z = percent / 100.0;
                window.__gianoZoomFactor = z;
                document.documentElement.style.zoom = String(z);
                applyLayout();
            };

            function setupTapDetection() {
                if (window.__gianoTapInit || location.hostname.indexOf('id.zalo.me') !== -1) return;
                window.__gianoTapInit = true;

                document.addEventListener('click', function(e) {
                    var target = e.target;
                    if (!target || target.id === '__giano_back_btn') return;

                    if (document.body && document.body.classList.contains('__giano_in_chat')) {
                        var inHeader = target.closest('header, [id*="header"], [class*="header"]');
                        if (inHeader && e.clientX < 120 * getZoomFactor() && e.clientY < 80 * getZoomFactor()) {
                            e.preventDefault();
                            e.stopPropagation();
                            exitChatMode();
                            return;
                        }
                    }

                    var nav = document.querySelector('#main-tab');
                    if (nav && nav.contains(target)) {
                        setTimeout(exitChatMode, 200);
                        return;
                    }

                    var inConvList = target.closest('#conversationListId, .conv-item, [id*="search-result"], [data-id*="conv"]');
                    if (inConvList) {
                        setTimeout(function() {
                            if (document.querySelector('#richInput, #chatInput, #messageView')) {
                                enterChatMode();
                            }
                        }, 160);
                        return;
                    }

                    var cols = getActiveColumns();
                    if (cols.isContacts && cols.sb && cols.sb.contains(target)) {
                        var inInput = target.closest('input, textarea, [id*="search-input"]');
                        if (inInput) return;
                        setTimeout(function() {
                            enterChatMode();
                        }, 160);
                        return;
                    }

                    // Fallback: opening a friend/group chat from inside Contacts detail pane
                    if (cols.detail && cols.detail.contains(target)) {
                        setTimeout(function() {
                            if (document.querySelector('#richInput, #chatInput, #messageView')) {
                                enterChatMode();
                            }
                        }, 180);
                    }
                }, true);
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
                                width: 100vw !important;
                                max-width: 100vw !important;
                                min-width: 0 !important;
                                margin: 0 !important;
                                padding: 0 !important;
                                overflow-x: hidden !important;
                                background-color: #E8F3FF !important;
                            }
                            .wrapper-page, .zLogin-layout, .body, .content, .card, .qr-container {
                                width: 100% !important;
                                max-width: calc(100vw - 24px) !important;
                                min-width: 0 !important;
                                box-sizing: border-box !important;
                                margin-left: auto !important;
                                margin-right: auto !important;
                            }
                            .body, .content, .card {
                                padding-left: 12px !important;
                                padding-right: 12px !important;
                            }
                            ::-webkit-scrollbar {
                                width: 0px !important;
                                height: 0px !important;
                                display: none !important;
                            }
                        `;
                    } else {
                        style.textContent = `
                            html, body {
                                width: 100% !important;
                                height: 100% !important;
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
                            #__giano_back_btn {
                                display: none;
                                position: fixed;
                                top: 10px;
                                left: 8px;
                                z-index: 99999;
                                width: 34px;
                                height: 34px;
                                border-radius: 50%;
                                border: none;
                                background: rgba(0, 104, 255, 0.92);
                                color: #ffffff;
                                font-size: 18px;
                                line-height: 34px;
                                text-align: center;
                                box-shadow: 0 2px 6px rgba(0,0,0,0.3);
                            }
                            body.__giano_in_chat #__giano_back_btn {
                                display: block;
                            }
                            body.__giano_in_chat header,
                            body.__giano_in_chat [id*="header"] {
                                padding-left: 46px !important;
                            }
                            @media (max-width: 900px) {
                                #main-tab {
                                    width: 52px !important;
                                    min-width: 52px !important;
                                    flex: 0 0 52px !important;
                                }
                            }
                        `;
                    }
                    document.head.appendChild(style);
                }

                setupTapDetection();
                setTimeout(function() {
                    if (isLoginPage) {
                        var sw = document.documentElement.scrollWidth;
                        var iw = window.innerWidth;
                        if (sw > iw + 2) {
                            document.documentElement.style.zoom = (iw / sw).toFixed(3);
                        }
                    } else {
                        applyLayout();
                    }
                }, 400);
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

    var onLoadProgressChanged: ((Int) -> Unit)? = null
    var fileChooserHandler: ((ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean)? = null

    private var lastBadgeCount = 0
    private var lastNotifyTimestamp = 0L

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
        (wv.parent as? ViewGroup)?.removeView(wv)
    }

    fun reload() {
        isInitialPageLoaded = false
        webView?.reload()
    }

    fun setCssZoom(percent: Int) {
        webView?.evaluateJavascript(
            "if (window.__gianoApplyZoom) { window.__gianoApplyZoom($percent); }",
            null
        )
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
