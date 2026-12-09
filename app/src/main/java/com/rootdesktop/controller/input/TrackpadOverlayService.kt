package com.rootdesktop.controller.input

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.rootdesktop.controller.root.RootManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class TrackpadOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rootManager = RootManager()

    private var cursorX = 540f
    private var cursorY = 960f
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(WindowManager::class.java)
        attachTrackpadOverlay()
    }

    override fun onDestroy() {
        overlayView?.let { windowManager.removeView(it) }
        overlayView = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundNotification() {
        val channelId = "trackpad_overlay_channel"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Virtual Trackpad Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("Desktop Trackpad Active")
            .setContentText("Use phone screen to control desktop cursor")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
        startForeground(101, notification)
    }

    private fun attachTrackpadOverlay() {
        val params = WindowManager.LayoutParams(
            720,
            460,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 48
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E61E293B"))
                cornerRadius = 32f
                setStroke(2, Color.parseColor("#38BDF8"))
            }
            setPadding(24, 20, 24, 20)
        }

        val header = TextView(this).apply {
            text = "Virtual Trackpad (Drag to Move • Tap to Click)"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
        }

        val padArea = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F172A"))
                cornerRadius = 20f
            }
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        lastTouchX = event.x
                        lastTouchY = event.y
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.x - lastTouchX) * 1.4f
                        val dy = (event.y - lastTouchY) * 1.4f
                        lastTouchX = event.x
                        lastTouchY = event.y
                        cursorX = (cursorX + dx).coerceIn(0f, 1920f)
                        cursorY = (cursorY + dy).coerceIn(0f, 1920f)
                    }
                    MotionEvent.ACTION_UP -> {
                        if (kotlin.math.abs(event.x - lastTouchX) < 4f &&
                            kotlin.math.abs(event.y - lastTouchY) < 4f
                        ) {
                            injectTap(cursorX.toInt(), cursorY.toInt())
                        }
                    }
                }
                true
            }
        }

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 12, 0, 0)
        }

        val leftClick = Button(this).apply {
            text = "Left Click"
            setOnClickListener { injectTap(cursorX.toInt(), cursorY.toInt()) }
        }
        val backBtn = Button(this).apply {
            text = "Back (Esc)"
            setOnClickListener { injectKey(4) }
        }
        val closeBtn = Button(this).apply {
            text = "Close"
            setOnClickListener { stopSelf() }
        }

        val btnLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        buttonRow.addView(leftClick, btnLp)
        buttonRow.addView(backBtn, btnLp)
        buttonRow.addView(closeBtn, btnLp)

        container.addView(header)
        container.addView(
            padArea,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = 12
            }
        )
        container.addView(buttonRow)

        overlayView = container
        windowManager.addView(container, params)
    }

    private fun injectTap(x: Int, y: Int) {
        serviceScope.launch {
            rootManager.execute("input tap $x $y", recordLog = false)
        }
    }

    private fun injectKey(keyCode: Int) {
        serviceScope.launch {
            rootManager.execute("input keyevent $keyCode", recordLog = false)
        }
    }
}
