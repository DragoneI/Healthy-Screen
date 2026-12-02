package com.healthyscreen.healthy_screen

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val action = intent.action
        val handled = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            (Build.VERSION.SDK_INT >= 31 &&
                action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
        if (!handled) return

        val pending = goAsync()
        Thread {
            try {
                // 1) Alarmes de phase (perdues au redémarrage / à la révocation de permission).
                AlarmScheduler.scheduleAll(ctx)
                // 2) Alarme de reprise d'une pause temporaire.
                PauseController.rescheduleResumeIfNeeded(ctx)
                // 3) Remet l'écran dans la bonne phase tout de suite.
                if (!AutomationState.isPaused(ctx)) PhaseApplier.applyCurrent(ctx)
            } finally {
                pending.finish()
            }
        }.start()
    }
}