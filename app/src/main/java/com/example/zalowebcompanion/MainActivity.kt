package com.example.zalowebcompanion

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webContainer: FrameLayout
    private lateinit var menuButton: ImageButton
    private var webView: WebView? = null
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var currentScale = 0

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(this, "Cần cấp quyền Thông báo để nhận tin nhắn Gia Nô", Toast.LENGTH_LONG).show()
            }
        }

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = filePathCallback
            filePathCallback = null
            if (callback == null) return@registerForActivityResult
            val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            callback.onReceiveValue(uris)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Match status bar color to Zalo Mobile blue
        window.statusBarColor = 0xFF0068FF.toInt()
        window.navigationBarColor = 0xFFFFFFFF.toInt()

        val root = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        webContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Subtle floating 3-dot menu button so main screen looks like native Zalo Mobile
        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x550068FF)
        }

        menuButton = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_more)
            setColorFilter(0xFFFFFFFF.toInt())
            background = pillBg
            contentDescription = "Tùy chọn"
            setPadding(18, 18, 18, 18)
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            ).apply {
                setMargins(0, 0, 28, 160)
            }
            layoutParams = lp
            setOnClickListener { showQuickMenu(it) }
        }

        root.addView(webContainer)
        root.addView(menuButton)
        setContentView(root)

        requestNotificationPermission()
        startKeepAliveService()

        WebViewHolder.fileChooserHandler = { callback, params ->
            filePathCallback?.onReceiveValue(null)
            filePathCallback = callback
            val intent = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            try {
                fileChooserLauncher.launch(intent)
                true
            } catch (e: Exception) {
                filePathCallback = null
                false
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val wv = webView
                if (wv != null && wv.canGoBack()) {
                    wv.goBack()
                } else {
                    WebViewHolder.dispatchEscapeKey()
                    moveTaskToBack(true)
                }
            }
        })
    }

    private fun showQuickMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, 1, 0, "Tải lại trang")
        popup.menu.add(0, 2, 1, "Đổi tỷ lệ thu phóng")
        popup.menu.add(0, 3, 2, "Cấp quyền chạy ngầm (Pin)")
        popup.menu.add(0, 4, 3, "Ẩn nút menu này")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> WebViewHolder.reload()
                2 -> {
                    currentScale = (currentScale + 1) % 3
                    when (currentScale) {
                        0 -> {
                            webView?.setInitialScale(0)
                            Toast.makeText(this, "Tỷ lệ: Tự động", Toast.LENGTH_SHORT).show()
                        }
                        1 -> {
                            webView?.setInitialScale(85)
                            Toast.makeText(this, "Tỷ lệ: 85%", Toast.LENGTH_SHORT).show()
                        }
                        2 -> {
                            webView?.setInitialScale(100)
                            Toast.makeText(this, "Tỷ lệ: 100%", Toast.LENGTH_SHORT).show()
                        }
                    }
                    WebViewHolder.reload()
                }
                3 -> requestIgnoreBatteryOptimization()
                4 -> {
                    menuButton.visibility = View.GONE
                    Toast.makeText(this, "Đã ẩn nút menu (mở lại app để hiện)", Toast.LENGTH_SHORT).show()
                }
            }
            true
        }
        popup.show()
    }

    override fun onStart() {
        super.onStart()
        WebViewHolder.isAppInForeground = true
        webView = WebViewHolder.attachToContainer(webContainer, this)
    }

    override fun onStop() {
        WebViewHolder.isAppInForeground = false
        WebViewHolder.detachFromContainer()
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) {
            WebViewHolder.fileChooserHandler = null
        }
        super.onDestroy()
    }

    private fun startKeepAliveService() {
        val intent = Intent(this, KeepAliveService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimization() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } else {
            Toast.makeText(this, "Đã tắt tối ưu pin cho Gia Nô", Toast.LENGTH_SHORT).show()
        }
    }
}
