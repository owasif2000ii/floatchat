package com.example.floatchat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

class FloatingService : Service() {

    companion object {
        var instance: FloatingService? = null
    }

    private lateinit var wm: WindowManager
    private lateinit var root: FrameLayout
    private lateinit var bubble: TextView
    private lateinit var panel: LinearLayout
    private lateinit var msgBox: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var lp: WindowManager.LayoutParams
    private var attached = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        startAsForeground()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        buildViews()
        ChatStore.onChange = { refresh() }
        refresh()
    }

    override fun onDestroy() {
        hideOverlay()
        ChatStore.onChange = null
        instance = null
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("float", "FloatChat", NotificationManager.IMPORTANCE_LOW)
        )
        val n: Notification = Notification.Builder(this, "float")
            .setContentTitle("FloatChat is running")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun buildViews() {
        val purple = 0xFF6750A4.toInt()
        root = FrameLayout(this)

        bubble = TextView(this).apply {
            text = "💬"
            textSize = 26f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(purple)
            }
            layoutParams = FrameLayout.LayoutParams(dp(56), dp(56))
        }

        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.WHITE)
            }
            elevation = dp(8).toFloat()
            layoutParams = FrameLayout.LayoutParams(dp(300), dp(380))
            visibility = View.GONE
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(
                    dp(16).toFloat(), dp(16).toFloat(),
                    dp(16).toFloat(), dp(16).toFloat(), 0f, 0f, 0f, 0f
                )
                setColor(purple)
            }
        }
        header.addView(TextView(this).apply {
            text = "FloatChat"
            setTextColor(Color.WHITE)
            textSize = 16f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(this).apply {
            text = "—"
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(dp(12), 0, dp(4), 0)
            setOnClickListener { setCollapsed(true) }
        })
        panel.addView(header)

        scroll = ScrollView(this)
        msgBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        scroll.addView(msgBox)
        panel.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }
        val et = EditText(this).apply {
            hint = "Message"
            textSize = 14f
            maxLines = 3
        }
        inputRow.addView(et, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        inputRow.addView(TextView(this).apply {
            text = "Send"
            setTextColor(purple)
            textSize = 15f
            setPadding(dp(12), dp(8), dp(8), dp(8))
            setOnClickListener {
                ChatStore.send(et.text.toString())
                et.setText("")
            }
        })
        panel.addView(inputRow)

        root.addView(bubble)
        root.addView(panel)

        lp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(200)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        bubble.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = e.rawX
                    touchY = e.rawY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - touchX).toInt()
                    val dy = (e.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    lp.x = startX + dx
                    lp.y = startY + dy
                    if (attached) wm.updateViewLayout(root, lp)
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) setCollapsed(false)
                }
            }
            true
        }
    }

    private fun setCollapsed(collapsed: Boolean) {
        bubble.visibility = if (collapsed) View.VISIBLE else View.GONE
        panel.visibility = if (collapsed) View.GONE else View.VISIBLE
        lp.flags = if (collapsed) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        } else {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        if (attached) wm.updateViewLayout(root, lp)
        if (!collapsed) refresh()
    }

    private fun refresh() {
        msgBox.removeAllViews()
        for (m in ChatStore.messages) {
            val tv = TextView(this).apply {
                text = m.text
                textSize = 14f
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setTextColor(if (m.mine) Color.WHITE else Color.BLACK)
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(if (m.mine) 0xFF6750A4.toInt() else 0xFFE7E0EC.toInt())
                }
            }
            val p = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = if (m.mine) Gravity.END else Gravity.START
                topMargin = dp(6)
            }
            msgBox.addView(tv, p)
        }
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    fun showOverlay() {
        if (!attached) {
            setCollapsed(true)
            wm.addView(root, lp)
            attached = true
        }
    }

    fun hideOverlay() {
        if (attached) {
            wm.removeView(root)
            attached = false
        }
    }
}
