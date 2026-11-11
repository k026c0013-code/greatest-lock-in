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
 * Full-screen restriction window (ADR-006, revised 2026-11-11).
 *
 * Preferred type is TYPE_APPLICATION_OVERLAY ("他のアプリの上に重ねて表示"): the platform draws it above apps but
 * BELOW system surfaces — keyguard, power menu, notification shade, call/alarm heads-ups, volume — so those can
 * never be covered. TYPE_ACCESSIBILITY_OVERLAY is drawn above them (measured: it covered the power menu and the
 * call heads-up), so it is only a fallback when the overlay permission is missing; then the transient/suspend
 * rules in the service are the only protection and the UI reports it.
 *
 * Invariant: zero or one overlay view is attached (G-7). [show] while visible only updates the text.
 * Plain Views are used (not Compose) so the window needs no lifecycle owner and stays light.
 */
class LockOverlayController(
    private val serviceContext: Context,
    /** True → TYPE_APPLICATION_OVERLAY (needs Settings.canDrawOverlays); false → accessibility overlay fallback. */
    private val useApplicationOverlay: () -> Boolean,
    private val onOpenEmergency: () -> Unit,
    private val onOpenPhone: () -> Unit,
) {
    // An overlay added through the accessibility service's WindowManager is bound to the service's window token
    // and lands on the accessibility layer even with TYPE_APPLICATION_OVERLAY (measured: token type 2032, base
    // layer 111000, above the power menu). The application context gives a normal app-overlay window.
    private val appContext: Context = serviceContext.applicationContext
    private val serviceWm = serviceContext.getSystemService(WindowManager::class.java)
    private val appWm = appContext.getSystemService(WindowManager::class.java)
    private var wm: WindowManager = serviceWm
    private var ctx: Context = serviceContext
    private var root: View? = null
    private var untilText: TextView? = null

    val isShowing: Boolean get() = root != null

    /** Window type of the visible overlay, so a permission change can re-create it with the right type. */
    var currentType: Int? = null
        private set

    val isBelowSystemUi: Boolean get() = currentType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    /** @return false if the window could not be added. */
    fun show(until: Instant?): Boolean {
        root?.let {
            val wanted = if (useApplicationOverlay()) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            if (wanted == currentType) {
                untilText?.text = untilLabel(until)
                return true
            }
            hide() // permission changed: re-create with the safer type
        }
        val appOverlay = useApplicationOverlay()
        val windowType = if (appOverlay) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        }
        wm = if (appOverlay) appWm else serviceWm
        ctx = if (appOverlay) appContext else serviceContext
        val view = build(until)
        currentType = windowType
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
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
        currentType = null
        runCatching { wm.removeViewImmediate(v) }
    }

    private fun build(until: Instant?): View {
        val ctx = ctx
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
        }
    }

    private fun button(label: String, action: () -> Unit, emergency: Boolean = false) = Button(ctx).apply {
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

    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    companion object {
        const val WINDOW_TITLE = "GliLockOverlay"
        private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d(E) HH:mm", Locale.JAPANESE)
    }
}
