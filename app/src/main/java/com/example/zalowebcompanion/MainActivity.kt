package com.example.zalowebcompanion

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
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
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webContainer: FrameLayout
    private lateinit var toolbar: LinearLayout
    private var webView: WebView? = null
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var currentScale = 0 // 0 = auto fit, 1 = 75%, 2 = 100%

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(this, "Cần cấp quyền Thông báo để nhận tin nhắn Zalo", Toast.LENGTH_LONG).show()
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

    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 12, 16, 12)
            setBackgroundColor(0xFF0068FF.toInt())
        }

        val btnReload = Button(this).apply {
            text = "Tải lại"
            textSize = 12f
            setOnClickListener { WebViewHolder.reload() }
        }

        val btnZoom = Button(this).apply {
            text = "Thu phóng"
            textSize = 12f
            setOnClickListener {
                currentScale = (currentScale + 1) % 3
                when (currentScale) {
                    0 -> {
                        webView?.setInitialScale(0)
                        Toast.makeText(this@MainActivity, "Tỷ lệ: Tự động", Toast.LENGTH_SHORT).show()
                    }
                    1 -> {
                        webView?.setInitialScale(75)
                        Toast.makeText(this@MainActivity, "Tỷ lệ: 75%", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        webView?.setInitialScale(100)
                        Toast.makeText(this@MainActivity, "Tỷ lệ: 100%", Toast.LENGTH_SHORT).show()
                    }
                }
                WebViewHolder.reload()
            }
        }

        val btnBattery = Button(this).apply {
            text = "Chạy ngầm"
            textSize = 12f
            setOnClickListener { requestIgnoreBatteryOptimization() }
        }

        val btnHide = Button(this).apply {
            text = "Ẩn thanh"
            textSize = 12f
            setOnClickListener {
                toolbar.visibility = View.GONE
                Toast.makeText(this@MainActivity, "Đã ẩn thanh công cụ (mở lại app để hiện)", Toast.LENGTH_SHORT).show()
            }
        }

        toolbar.addView(btnReload)
        toolbar.addView(btnZoom)
        toolbar.addView(btnBattery)
        toolbar.addView(btnHide)

        webContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        root.addView(toolbar)
        root.addView(webContainer)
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
                    moveTaskToBack(true)
                }
            }
        })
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
            Toast.makeText(this, "Đã tắt tối ưu pin cho ứng dụng", Toast.LENGTH_SHORT).show()
        }
    }
}
