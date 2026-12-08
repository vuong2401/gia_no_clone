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
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : AppCompatActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var webContainer: FrameLayout
    private lateinit var loadingOverlay: LinearLayout
    private lateinit var menuButton: ImageButton
    private var webView: WebView? = null
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var currentZoomIndex = 0 // 0 = 100%, 1 = 90%, 2 = 80%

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

            val data = result.data
            val clipData = data?.clipData
            if (result.resultCode == RESULT_OK && clipData != null && clipData.itemCount > 0) {
                val uris = Array(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
                callback.onReceiveValue(uris)
            } else {
                val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
                callback.onReceiveValue(uris)
            }
        }

    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = 0xFF18191D.toInt()
        window.navigationBarColor = 0xFF18191D.toInt()
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(0xFF18191D.toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom)
            windowInsets
        }

        webContainer = FrameLayout(this).apply {
            setBackgroundColor(0xFF18191D.toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        loadingOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF18191D.toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            val progressBar = ProgressBar(this@MainActivity).apply {
                isIndeterminate = true
            }
            val label = TextView(this@MainActivity).apply {
                text = "Đang kết nối Gia Nô..."
                setTextColor(0xFFB0B3B8.toInt())
                textSize = 14f
                setPadding(0, 24, 0, 0)
            }
            addView(progressBar)
            addView(label)
        }

        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x770068FF)
        }

        menuButton = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_more)
            setColorFilter(0xFFFFFFFF.toInt())
            background = pillBg
            contentDescription = "Tùy chọn"
            setPadding(18, 18, 18, 18)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            ).apply {
                setMargins(0, 0, 24, 150)
            }
            setOnClickListener { showQuickMenu(it) }
        }

        rootContainer.addView(webContainer)
        rootContainer.addView(loadingOverlay)
        rootContainer.addView(menuButton)
        setContentView(rootContainer)

        WebViewHolder.onLoadProgressChanged = { progress ->
            runOnUiThread {
                if (progress >= 90 || WebViewHolder.isInitialPageLoaded) {
                    loadingOverlay.visibility = View.GONE
                } else {
                    loadingOverlay.visibility = View.VISIBLE
                }
            }
        }

        requestNotificationPermission()
        startKeepAliveService()

        WebViewHolder.fileChooserHandler = { callback, params ->
            filePathCallback?.onReceiveValue(null)
            filePathCallback = callback
            val intent = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            if (params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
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
                WebViewHolder.handleBack {
                    moveTaskToBack(true)
                }
            }
        })
    }

    private fun showQuickMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, 1, 0, "Tải lại trang")
        popup.menu.add(0, 2, 1, "Đổi tỷ lệ thu phóng (100% / 90% / 80%)")
        popup.menu.add(0, 3, 2, "Cấp quyền chạy ngầm (Pin)")
        popup.menu.add(0, 4, 3, "Ẩn nút menu này")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    loadingOverlay.visibility = View.VISIBLE
                    WebViewHolder.reload()
                }
                2 -> {
                    currentZoomIndex = (currentZoomIndex + 1) % 3
                    val zoomPercent = when (currentZoomIndex) {
                        0 -> 100
                        1 -> 90
                        else -> 80
                    }
                    WebViewHolder.setCssZoom(zoomPercent)
                    Toast.makeText(this, "Tỷ lệ: $zoomPercent%", Toast.LENGTH_SHORT).show()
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
        loadingOverlay.visibility = if (WebViewHolder.isInitialPageLoaded) View.GONE else View.VISIBLE
    }

    override fun onStop() {
        WebViewHolder.isAppInForeground = false
        WebViewHolder.detachFromContainer()
        super.onStop()
    }

    override fun onDestroy() {
        WebViewHolder.onLoadProgressChanged = null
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
