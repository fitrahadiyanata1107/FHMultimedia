package com.fh.multimedia

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.graphics.toColorInt
import com.fh.multimedia.data.remote.AdBlocker
import kotlin.math.abs

/**
 * Shared state for the floating overlay popup window.
 */
object FloatingPopupState {
    @Volatile
    var isRunning: Boolean = false

    @Volatile
    var currentTitle: String = "FH Multimedia"

    @Volatile
    var currentSubtitle: String = "Siap digunakan di atas aplikasi lain"

    @Volatile
    var activeEmbedUrl: String? = null
}

/**
 * Foreground Service managing a draggable floating bubble and expandable mini-card overlay.
 */
class FloatingPopupService : Service() {

    companion object {
        private const val CHANNEL_ID = "fh_multimedia_popup_channel"
        private const val NOTIF_ID = 7701

        /** Returns true if the app holds SYSTEM_ALERT_WINDOW overlay permission. */
        fun canDrawOverlay(context: Context): Boolean =
            Settings.canDrawOverlays(context)

        /** Starts the floating overlay foreground service when overlay permission is granted. */
        fun startPopup(context: Context) {
            if (!canDrawOverlay(context)) return
            val intent = Intent(context, FloatingPopupService::class.java)
            context.startForegroundService(intent)
        }

        /** Stops the floating overlay foreground service. */
        fun stopPopup(context: Context) {
            context.stopService(Intent(context, FloatingPopupService::class.java))
        }
    }

    private lateinit var windowManager: WindowManager
    private var rootView: View? = null
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var isExpanded = true
    private var showWebMini = false
    private var miniWebView: WebView? = null
    private var titleView: TextView? = null
    private var subtitleView: TextView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        FloatingPopupState.isRunning = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
        showFloatingWindow()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        refreshLabels()
        return START_STICKY
    }

    override fun onDestroy() {
        FloatingPopupState.isRunning = false
        runCatching {
            miniWebView?.destroy()
            rootView?.let { windowManager.removeView(it) }
        }
        miniWebView = null
        rootView = null
        super.onDestroy()
    }

    private fun startForegroundNotification() {
        val mgr = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            CHANNEL_ID,
            "FH Multimedia Popup",
            NotificationManager.IMPORTANCE_LOW
        )
        mgr.createNotificationChannel(ch)
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            },
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FH Multimedia Popup Aktif")
            .setContentText("Ketuk untuk kembali ke tampilan penuh")
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notification)
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).toInt()

    private fun showFloatingWindow() {
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        layoutParams = WindowManager.LayoutParams(
            dp(286),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(24)
            y = dp(90)
        }

        rebuildUi()
    }

    private fun refreshLabels() {
        titleView?.text = FloatingPopupState.currentTitle
        subtitleView?.text = FloatingPopupState.currentSubtitle
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun rebuildUi() {
        runCatching {
            miniWebView?.destroy()
            miniWebView = null
            rootView?.let { windowManager.removeView(it) }
        }

        val container = FrameLayout(this)

        if (!isExpanded) {
            layoutParams.width = WindowManager.LayoutParams.WRAP_CONTENT
            layoutParams.height = WindowManager.LayoutParams.WRAP_CONTENT

            val bubble = TextView(this).apply {
                text = "FH"
                setTextColor("#22D3EE".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor("#150C38".toColorInt())
                    setStroke(dp(2), "#8B5CF6".toColorInt())
                }
                elevation = dp(8).toFloat()
            }
            attachDragAndTap(bubble) {
                isExpanded = true
                rebuildUi()
            }
            container.addView(bubble)
        } else {
            layoutParams.width = dp(296)
            layoutParams.height = WindowManager.LayoutParams.WRAP_CONTENT

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = dp(18).toFloat()
                    setColor("#F40D0F1C".toColorInt())
                    setStroke(dp(1), "#8B5CF6".toColorInt())
                }
                elevation = dp(12).toFloat()
                setPadding(dp(12), dp(10), dp(12), dp(12))
            }

            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dragTitle = TextView(this).apply {
                text = "FH Multimedia • Geser"
                setTextColor("#FACC15".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val minBtn = TextView(this).apply {
                text = " _ "
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(dp(8), dp(2), dp(8), dp(2))
                setOnClickListener {
                    isExpanded = false
                    showWebMini = false
                    rebuildUi()
                }
            }
            val closeBtn = TextView(this).apply {
                text = " ✕ "
                setTextColor("#FCA5A5".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(dp(8), dp(2), dp(4), dp(2))
                setOnClickListener { stopSelf() }
            }
            header.addView(dragTitle)
            header.addView(minBtn)
            header.addView(closeBtn)
            attachDragAndTap(dragTitle) {}
            card.addView(header)

            titleView = TextView(this).apply {
                text = FloatingPopupState.currentTitle
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(6), 0, dp(2))
            }
            card.addView(titleView)

            subtitleView = TextView(this).apply {
                text = FloatingPopupState.currentSubtitle
                setTextColor("#CBD5E1".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 0, 0, dp(8))
            }
            card.addView(subtitleView)

            val embedUrl = FloatingPopupState.activeEmbedUrl
            if (showWebMini && !embedUrl.isNullOrBlank()) {
                val web = WebView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(160)
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString()
                            if (AdBlocker.isAdRequest(reqUrl, embedUrl)) {
                                return AdBlocker.emptyResponseForUrl(reqUrl)
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val target = request?.url?.toString().orEmpty()
                            return !AdBlocker.isSameOrAllowedPlayerHost(target, embedUrl)
                        }
                    }
                    loadUrl(embedUrl)
                }
                miniWebView = web
                card.addView(web)
            }

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(6), 0, 0)
            }
            val openAppBtn = Button(this).apply {
                text = "Buka Penuh"
                textSize = 11f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor("#7C3AED".toColorInt())
                }
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener {
                    val launch = Intent(this@FloatingPopupService, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    }
                    startActivity(launch)
                }
            }
            btnRow.addView(openAppBtn)

            if (!embedUrl.isNullOrBlank()) {
                val togglePlayerBtn = Button(this).apply {
                    text = if (showWebMini) "Sembunyikan" else "Mini Video"
                    textSize = 11f
                    setTextColor("#0F172A".toColorInt())
                    background = GradientDrawable().apply {
                        cornerRadius = dp(10).toFloat()
                        setColor("#22D3EE".toColorInt())
                    }
                    layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f)
                    setOnClickListener {
                        showWebMini = !showWebMini
                        rebuildUi()
                    }
                }
                btnRow.addView(togglePlayerBtn)
            }
            card.addView(btnRow)
            container.addView(card)
        }

        rootView = container
        runCatching { windowManager.addView(container, layoutParams) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndTap(target: View, onTap: () -> Unit) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        target.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) moved = true
                    layoutParams.x = initialX + dx
                    layoutParams.y = initialY + dy
                    runCatching { rootView?.let { windowManager.updateViewLayout(it, layoutParams) } }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onTap()
                    true
                }
                else -> false
            }
        }
    }
}
