package com.dawnwake.app.ui.wake

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.dawnwake.app.data.WakeRuntimeState
import com.dawnwake.app.engine.LightCurveEngine

/**
 * 悬浮窗级锁屏全屏日出兜底控制器（专治 ColorOS 16/17 等国产 ROM 后台拦截 startActivity）
 *
 * 当应用处于后台且息屏时，若系统或厂商 ROM 拦截了 Activity 拉起（WakeAlarmActivity 未能出现在前台），
 * 且用户已授予 SYSTEM_ALERT_WINDOW（悬浮窗权限），前台服务直接通过 WindowManager 挂载全屏锁屏日出窗口，
 * 物理驱动屏幕亮度（6% -> 100%）与 1600K -> 5600K 色温渐变，彻底绕过后台 Activity 限制。
 */
class SunriseOverlayController(
    private val context: Context,
    private val onSnooze: () -> Unit,
    private val onDismiss: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var rootView: FrameLayout? = null
    private var gradientDrawable: GradientDrawable? = null
    private var timeText: TextView? = null
    private var statusText: TextView? = null
    private var headphoneText: TextView? = null
    private var controlsContainer: LinearLayout? = null
    private var snoozeBtn: Button? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    val isShowing: Boolean
        get() = rootView != null

    // addView 成功本身不能证明窗口已经可以呈现光线。
    val isPresenting: Boolean
        get() = rootView?.let {
            it.isAttachedToWindow && it.isShown && it.windowVisibility == View.VISIBLE &&
                it.display?.state == android.view.Display.STATE_ON
        } == true

    @Suppress("DEPRECATION")
    fun showOrUpdate(state: WakeRuntimeState) {
        if (!Settings.canDrawOverlays(context)) return

        val intensity = LightCurveEngine.continuousIntensity(state.progress, state.curveType)
        val (topColor, bottomColor, kelvin) = SunrisePaletteMath.colorsFor(intensity)
        val isBright = intensity > 0.62f
        val fgPrimary = if (isBright) Color.parseColor("#1A140E") else Color.parseColor("#FAF5EC")
        val fgSecondary = if (isBright) Color.parseColor("#B31A140E") else Color.parseColor("#B8FAF5EC")
        val brightness = (0.06f + intensity * 0.94f).coerceIn(0.06f, 1.0f)

        if (rootView == null) {
            createAndAttachView(brightness)
        }

        val view = rootView ?: return
        gradientDrawable?.colors = intArrayOf(topColor, bottomColor)
        view.background = gradientDrawable

        timeText?.apply {
            text = state.alarmTimeLabel
            setTextColor(fgPrimary)
        }
        statusText?.apply {
            text = if (state.progress >= 1f) {
                "屏幕日出已达峰值 · ${kelvin}K · 100% 亮度"
            } else {
                "屏幕日出渐亮中 · ${kelvin}K · ${(6 + intensity * 94).toInt()}% 亮度"
            }
            setTextColor(fgPrimary)
        }
        headphoneText?.apply {
            text = if (state.headphoneConnected) {
                "耳机「${state.headphoneName ?: "已连接"}」轻柔响铃中"
            } else {
                "未连接耳机 · 已保持绝对静音"
            }
            setTextColor(fgSecondary)
        }
        snoozeBtn?.setTextColor(fgPrimary)

        layoutParams?.let { lp ->
            if (kotlin.math.abs(lp.screenBrightness - brightness) >= 0.01f ||
                (brightness == 1f && lp.screenBrightness != 1f)) {
                lp.screenBrightness = brightness
                runCatching { windowManager.updateViewLayout(view, lp) }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun createAndAttachView(initialBrightness: Float) {
        try {
            val gd = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#3B0E07"), Color.parseColor("#1A0604"))
            )
            gradientDrawable = gd

            val container = FrameLayout(context).apply {
                background = gd
                keepScreenOn = true
            }

            val centerCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }

            val tvTime = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 76f)
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                gravity = Gravity.CENTER
            }
            val tvStatus = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
            }
            val tvHp = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, 0)
            }

            centerCol.addView(tvTime)
            centerCol.addView(tvStatus)
            centerCol.addView(tvHp)

            container.addView(
                centerCol,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )

            val bottomCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(28), 0, dp(28), dp(48))
            }

            val btnSnooze = Button(context).apply {
                text = "小睡 5 分钟（保持微光）"
                isAllCaps = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), Color.parseColor("#88FF9A3C"))
                    setColor(Color.parseColor("#22000000"))
                }
                setOnClickListener { onSnooze() }
            }

            val btnDismiss = Button(context).apply {
                text = "我醒了 · 关闭微光与闹钟"
                isAllCaps = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTextColor(Color.parseColor("#140D04"))
                typeface = Typeface.DEFAULT_BOLD
                background = GradientDrawable().apply {
                    cornerRadius = dp(18).toFloat()
                    setColor(Color.parseColor("#FF9A3C"))
                }
                setOnClickListener { onDismiss() }
            }

            bottomCol.addView(
                btnSnooze,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply {
                    bottomMargin = dp(12)
                }
            )
            bottomCol.addView(
                btnDismiss,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(58))
            )

            container.addView(
                bottomCol,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM
                )
            )

            container.setOnClickListener {
                bottomCol.visibility = if (bottomCol.visibility == View.VISIBLE) View.INVISIBLE else View.VISIBLE
            }

            // 保留触控按钮，让系统把窗口焦点交给真正的日出页。
            val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags,
                PixelFormat.OPAQUE
            ).apply {
                gravity = Gravity.FILL
                screenBrightness = initialBrightness
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            windowManager.addView(container, lp)
            rootView = container
            timeText = tvTime
            statusText = tvStatus
            headphoneText = tvHp
            controlsContainer = bottomCol
            snoozeBtn = btnSnooze
            layoutParams = lp
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach lockscreen sunrise overlay", e)
        }
    }

    fun hide() {
        val view = rootView ?: return
        rootView = null
        timeText = null
        statusText = null
        headphoneText = null
        controlsContainer = null
        snoozeBtn = null
        layoutParams = null
        runCatching { windowManager.removeViewImmediate(view) }
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            v.toFloat(),
            context.resources.displayMetrics
        ).toInt()

    companion object {
        private const val TAG = "SunriseOverlay"
    }
}

object SunrisePaletteMath {
    fun colorsFor(u: Float): Triple<Int, Int, Int> {
        val x = u.coerceIn(0f, 1f)
        return when {
            x < 0.25f -> {
                val t = x / 0.25f
                Triple(
                    lerpArgb(0xFF3B0E07.toInt(), 0xFF8E250E.toInt(), t),
                    lerpArgb(0xFF1A0604.toInt(), 0xFF400F0A.toInt(), t),
                    (1600 + 500 * t).toInt()
                )
            }
            x < 0.55f -> {
                val t = (x - 0.25f) / 0.30f
                Triple(
                    lerpArgb(0xFF8E250E.toInt(), 0xFFE87624.toInt(), t),
                    lerpArgb(0xFF400F0A.toInt(), 0xFFB03E16.toInt(), t),
                    (2100 + 1100 * t).toInt()
                )
            }
            x < 0.82f -> {
                val t = (x - 0.55f) / 0.27f
                Triple(
                    lerpArgb(0xFFE87624.toInt(), 0xFFFCCE7E.toInt(), t),
                    lerpArgb(0xFFB03E16.toInt(), 0xFFF2A24C.toInt(), t),
                    (3200 + 1300 * t).toInt()
                )
            }
            else -> {
                val t = (x - 0.82f) / 0.18f
                Triple(
                    lerpArgb(0xFFFCCE7E.toInt(), 0xFFFFF9EE.toInt(), t),
                    lerpArgb(0xFFF2A24C.toInt(), 0xFFFFEACC.toInt(), t),
                    (4500 + 1100 * t).toInt()
                )
            }
        }
    }

    private fun lerpArgb(c0: Int, c1: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val a = 0xFF
        val r = (((c0 shr 16) and 0xFF) + ((((c1 shr 16) and 0xFF) - ((c0 shr 16) and 0xFF)) * f)).toInt()
        val g = (((c0 shr 8) and 0xFF) + ((((c1 shr 8) and 0xFF) - ((c0 shr 8) and 0xFF)) * f)).toInt()
        val b = ((c0 and 0xFF) + (((c1 and 0xFF) - (c0 and 0xFF)) * f)).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
