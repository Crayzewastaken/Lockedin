package com.lockedin.morning

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * The emergency exit. It is ALWAYS available, on every lock screen and on the scroll check-in.
 * Hold the button for 2 seconds (so you can't hit it by accident), pick a reason, done.
 * Every use is written to your history. Your streak uses a freeze if you have one.
 */
object Exit {
    const val HOLD_MS = 2000L

    private val REASONS = listOf(
        "Real emergency",
        "I need my phone for something important",
        "Not today (unwell, travelling, …)",
        "The app isn't working properly",
    )

    data class Result(val reason: String, val pausedHours: Int)

    /** A small "Hold to exit" chip. Holding it for [HOLD_MS] opens [Exit.ask]. */
    @SuppressLint("ClickableViewAccessibility")
    fun chip(a: Activity, onHeld: () -> Unit): TextView {
        val d = a.resources.displayMetrics.density
        val ui = Handler(Looper.getMainLooper())
        val base = "Hold to exit"
        val tv = TextView(a).apply {
            text = base
            textSize = 13f
            setTextColor(0xFFD0D0D6.toInt())
            gravity = Gravity.CENTER
            setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
            background = GradientDrawable().apply {
                setColor(0x66000000)
                setStroke((1 * d).toInt(), 0x55FFFFFF)
                cornerRadius = 20 * d
            }
            contentDescription = "Emergency exit. Press and hold for 2 seconds."
        }
        var downAt = 0L
        val tick = object : Runnable {
            override fun run() {
                val left = HOLD_MS - (System.currentTimeMillis() - downAt)
                if (left <= 0) {
                    tv.text = base
                    downAt = 0L
                    tv.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    onHeld()
                    return
                }
                tv.text = "Keep holding… ${(left / 1000) + 1}"
                ui.postDelayed(this, 100)
            }
        }
        tv.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downAt = System.currentTimeMillis(); ui.post(tick); true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val held = downAt != 0L
                    ui.removeCallbacks(tick)
                    if (held && System.currentTimeMillis() - downAt < 400) {
                        Toast.makeText(a, "Press and hold for 2 seconds to exit", Toast.LENGTH_SHORT).show()
                    }
                    downAt = 0L
                    tv.text = base
                    if (e.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                    true
                }
                else -> true
            }
        }
        return tv
    }

    /** "Why are you leaving?" → [onExit] with the reason (and an optional pause). */
    fun ask(a: Activity, what: String, onExit: (Result) -> Unit) {
        if (a.isFinishing) return
        val d = a.resources.displayMetrics.density
        var chosen = -1
        val pause = CheckBox(a).apply {
            text = "Also pause Locked In for 24 hours"
            setPadding((4 * d).toInt(), 0, 0, 0)
        }
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((22 * d).toInt(), (4 * d).toInt(), (22 * d).toInt(), 0)
            addView(TextView(a).apply {
                text = "This unlocks your phone now. It's saved in your history, and your streak uses a freeze if you have one."
                setTextColor(Color.GRAY)
            })
            addView(pause)
        }
        val dlg = AlertDialog.Builder(a)
            .setTitle("Leave $what?")
            .setSingleChoiceItems(REASONS.toTypedArray(), -1) { dialog, which ->
                chosen = which
                (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = true
            }
            .setView(box)
            .setPositiveButton("Unlock") { _, _ ->
                if (chosen >= 0) onExit(Result(REASONS[chosen], if (pause.isChecked) 24 else 0))
            }
            .setNegativeButton("Stay", null)
            .create()
        dlg.setOnShowListener { dlg.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = false }
        dlg.show()
    }

    /** Records the exit and applies the pause. Ends the morning session if one is running. */
    fun apply(a: Activity, r: Result, fromCheckIn: Boolean) {
        val p = Prefs(a)
        Stats.inc(a, Stats.EMERGENCIES)
        if (r.pausedHours > 0) pause(p, r.pausedHours)
        if (!fromCheckIn && p.active) Session.finish(a, "Emergency exit", r.reason)
        if (fromCheckIn) Stats.inc(a, "checkInExits")
    }

    fun pause(p: Prefs, hours: Int) {
        p.pausedUntil = System.currentTimeMillis() + hours * 3_600_000L
    }

    fun isPaused(p: Prefs): Boolean = p.pausedUntil > System.currentTimeMillis()
}
