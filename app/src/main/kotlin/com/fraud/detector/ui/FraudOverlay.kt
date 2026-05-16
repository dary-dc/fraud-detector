package com.fraud.detector.ui

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Lightweight floating banner shown over the in-call UI when the verdict
 * crosses into HIGH or BLOCKED. Lives outside Compose so it can be drawn from
 * a service without an Activity context.
 *
 * Renders as a non-touchable banner pinned to the top of the screen so the user
 * can still interact with the call. Tapping it dismisses; otherwise the service
 * removes it on call IDLE.
 */
class FraudOverlay(private val context: Context) {

    private val wm: WindowManager? =
        context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private var view: View? = null

    fun showOrUpdate(title: String, body: String, severe: Boolean) {
        if (!Settings.canDrawOverlays(context)) return
        val manager = wm ?: return

        val container = (view as? LinearLayout) ?: createView().also { fresh ->
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(24)
            }
            try {
                manager.addView(fresh, params)
                view = fresh
            } catch (_: WindowManager.BadTokenException) {
                // System refused (e.g. user revoked overlay permission mid-call).
                view = null
            }
        }

        val card = container ?: (view as? LinearLayout) ?: return
        val bg = card.background as GradientDrawable
        bg.setColor(if (severe) 0xFFB00020.toInt() else 0xFFE65100.toInt())

        (card.getChildAt(0) as TextView).text = title
        (card.getChildAt(1) as TextView).text = body
    }

    fun dismiss() {
        val v = view ?: return
        try { wm?.removeView(v) } catch (_: IllegalArgumentException) { /* not attached */ }
        view = null
    }

    private fun createView(): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0xFFB00020.toInt())
            }
            setOnClickListener { dismiss() }
        }
        val title = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val body = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        root.addView(title)
        root.addView(body)
        return root
    }

    private fun dp(v: Int): Int =
        (v * context.resources.displayMetrics.density).toInt()
}
