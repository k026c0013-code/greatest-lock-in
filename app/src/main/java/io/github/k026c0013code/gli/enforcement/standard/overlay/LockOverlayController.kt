package io.github.k026c0013code.gli.enforcement.standard.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Full-screen TYPE_ACCESSIBILITY_OVERLAY (ADR-006). Must be created with the AccessibilityService's own context.
 *
 * Invariant: zero or one overlay view is attached (G-7). [show] while visible only updates the text.
 * Plain Views are used (not Compose) so the window needs no lifecycle owner and stays light.
 */
class LockOverlayController(
    private val serviceContext: Context,
    private val onOpenEmergency: () -> Unit,
    private val onOpenPhone: () -> Unit,
    private val onOpenClock: () -> Unit,
) {
    private val wm = serviceContext.getSystemService(WindowManager::class.java)
    private var root: View? = null
    private var untilText: TextView? = null

    val isShowing: Boolean get() = root != null

    /** @return false if the window could not be added. */
    fun show(until: Instant?): Boolean {
        root?.let {
            untilText?.text = untilLabel(until)
            return true
        }
        val view = build(until)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // Not focusable: never steals keys (power/volume are untouched). Touchable: blocks taps below.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = WINDOW_TITLE // lets tests count overlay windows via `dumpsys window`
        }
        return try {
            wm.addView(view, params)
            root = view
            true
        } catch (e: RuntimeException) {
            // WindowManager.BadTokenException / IllegalStateException: report as OVERLAY_FAILED, never crash.
            root = null
            false
        }
    }

    fun hide() {
        val v = root ?: return
        root = null
        untilText = null
        runCatching { wm.removeViewImmediate(v) }
    }

    private fun build(until: Instant?): View {
        val ctx = serviceContext
        val dark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val bg = if (dark) 0xFF101418.toInt() else 0xFFF7F8FA.toInt()
        val fg = if (dark) 0xFFE8EDF3.toInt() else 0xFF1B2430.toInt()

        fun text(s: String, sp: Float, bold: Boolean = false) = TextView(ctx).apply {
            text = s
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(8), 0, dp(8))
        }

        val until = text(untilLabel(until), 20f).also { untilText = it }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(bg)
            setPadding(dp(32), dp(32), dp(32), dp(32))
            isClickable = true // consume touches
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            addView(text("Greatest Lock-in", 28f, bold = true))
            addView(text("今はあなたが設定した休息・集中時間です。", 18f))
            addView(until)
            addView(View(ctx), LinearLayout.LayoutParams(1, dp(24)))
            addView(button("緊急通報", onOpenEmergency, emergency = true))
            addView(button("電話", onOpenPhone))
            addView(button("時計・アラーム", onOpenClock))
        }
    }

    private fun button(label: String, action: () -> Unit, emergency: Boolean = false) = Button(serviceContext).apply {
        text = label
        isAllCaps = false
        if (emergency) {
            // Visually distinct (and first) so it can be found instantly; colour is not the only cue (label).
            setTextColor(0xFFFFFFFF.toInt())
            backgroundTintList = android.content.res.ColorStateList.valueOf(0xFFB3261E.toInt())
            textSize = 18f
        }
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(dp(240), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        }
    }

    private fun untilLabel(until: Instant?): String =
        if (until == null) "" else "解除予定：" + TIME.format(until.atZone(ZoneId.systemDefault()))

    private fun dp(v: Int) = (v * serviceContext.resources.displayMetrics.density).toInt()

    companion object {
        const val WINDOW_TITLE = "GliLockOverlay"
        private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d(E) HH:mm", Locale.JAPANESE)
    }
}
