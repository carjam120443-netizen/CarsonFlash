package com.carson.flash

import android.app.Service
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.LinearGradient
import android.graphics.Shader
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.roundToInt

/**
 * A movable, on-screen spotlight effect. This is a visual overlay and does not
 * steer or alter the phone's physical camera LED.
 */
class FloatingSpotlightService : Service() {
    private lateinit var windowManager: WindowManager
    private var spotlightView: SpotlightView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var moved = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopOverlay()
            stopSelf()
            return START_NOT_STICKY
        }
        if (spotlightView != null) return START_NOT_STICKY

        startForegroundCompat()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = SpotlightView(this)
        val params = WindowManager.LayoutParams(
            dp(210),
            dp(280),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(72)
            y = dp(150)
        }

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).roundToInt()
                    val dy = (event.rawY - downY).roundToInt()
                    if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(5)) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    runCatching { windowManager.updateViewLayout(view, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val closeTapped = !moved && event.x > view.width - dp(48) && event.y < dp(48)
                    if (closeTapped) {
                        stopOverlay()
                        stopSelf()
                    }
                    true
                }
                else -> true
            }
        }

        return try {
            windowManager.addView(view, params)
            spotlightView = view
            layoutParams = params
            START_NOT_STICKY
        } catch (_: Exception) {
            stopSelf()
            START_NOT_STICKY
        }
    }

    private fun startForegroundCompat() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Floating spotlight",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Controls the CarsonFlash floating spotlight"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this, 100, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, FloatingSpotlightService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 101, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val largeIcon = BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_carsonflash)
            .setLargeIcon(largeIcon)
            .setContentTitle("CarsonFlash")
            .setContentText("Floating spotlight is active")
            .setContentIntent(openAppPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Stop spotlight",
                    stopPendingIntent
                ).build()
            )
            .build()

        if (android.os.Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopOverlay() {
        spotlightView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        spotlightView = null
        layoutParams = null
    }

    override fun onDestroy() {
        stopOverlay()
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).roundToInt()

    private class SpotlightView(context: android.content.Context) : View(context) {
        private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 18, 28, 43)
            style = Paint.Style.FILL
        }
        private val closePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 20, 28, 40)
            style = Paint.Style.FILL
        }
        private val closeLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = dp(2).toFloat()
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        private val beam = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val sourceY = h * 0.73f

            beam.reset()
            beam.moveTo(cx - w * 0.08f, sourceY)
            beam.lineTo(w * 0.08f, h * 0.04f)
            beam.quadTo(cx, -h * 0.02f, w * 0.92f, h * 0.04f)
            beam.lineTo(cx + w * 0.08f, sourceY)
            beam.close()
            beamPaint.shader = LinearGradient(
                0f, 0f, 0f, sourceY,
                intArrayOf(Color.argb(0, 125, 220, 255), Color.argb(62, 160, 230, 255)),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(beam, beamPaint)
            beamPaint.shader = null

            val headTop = sourceY - dp(12)
            canvas.drawRoundRect(
                cx - dp(17).toFloat(), headTop, cx + dp(17).toFloat(), headTop + dp(11),
                dp(5).toFloat(), dp(5).toFloat(), bodyPaint
            )
            canvas.drawRoundRect(
                cx - dp(10).toFloat(), headTop + dp(8), cx + dp(10).toFloat(), h * 0.94f,
                dp(5).toFloat(), dp(5).toFloat(), bodyPaint
            )
            canvas.drawRoundRect(
                cx - dp(5).toFloat(), headTop + dp(20), cx + dp(5).toFloat(), h * 0.90f,
                dp(3).toFloat(), dp(3).toFloat(), detailPaint
            )

            val closeCx = w - dp(24).toFloat()
            val closeCy = dp(24).toFloat()
            canvas.drawCircle(closeCx, closeCy, dp(17).toFloat(), closePaint)
            canvas.drawLine(closeCx - dp(5), closeCy - dp(5), closeCx + dp(5), closeCy + dp(5), closeLinePaint)
            canvas.drawLine(closeCx + dp(5), closeCy - dp(5), closeCx - dp(5), closeCy + dp(5), closeLinePaint)
        }

        private fun dp(value: Int): Float =
            value * resources.displayMetrics.density
    }

    companion object {
        const val ACTION_STOP = "com.carson.flash.action.STOP_FLOATING_SPOTLIGHT"
        private const val CHANNEL_ID = "carsonflash_floating_spotlight"
        private const val NOTIFICATION_ID = 4101
    }
}
