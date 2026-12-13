package com.lockedin.morning.guard

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.lockedin.morning.App

/** Optional Do Not Disturb (priority only) while a focus session runs. Puts back what was there before. */
object Dnd {
    private val nm get() = App.ctx.getSystemService(NotificationManager::class.java)

    fun allowed(): Boolean = nm?.isNotificationPolicyAccessGranted == true

    fun ask(ctx: Context) = try {
        ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}

    fun on() {
        if (!App.settings.focusDnd || !allowed()) return
        val n = nm ?: return
        val cur = n.currentInterruptionFilter
        if (cur != NotificationManager.INTERRUPTION_FILTER_ALL) return // the user already chose a mode
        try {
            n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            App.settings.sp.edit().putBoolean("dndByUs", true).apply()
        } catch (_: Exception) {}
    }

    fun off() {
        val sp = App.settings.sp
        if (!sp.getBoolean("dndByUs", false)) return
        sp.edit().putBoolean("dndByUs", false).apply()
        if (!allowed()) return
        try {
            if (nm?.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                nm?.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        } catch (_: Exception) {}
    }
}
