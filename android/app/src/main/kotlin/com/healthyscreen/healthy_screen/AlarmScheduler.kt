package com.healthyscreen.healthy_screen

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

object AlarmScheduler {
    val PHASES = listOf("sunrise", "afternoon", "sunset", "night")

    private const val DUSK_STEP_REQUEST = 3003
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun canUseExact(am: AlarmManager): Boolean =
        Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()

    /** Exacte si la permission est accordée, sinon repli inexact (jamais d'abandon silencieux). */
    private fun setAlarm(am: AlarmManager, atMs: Long, pi: PendingIntent) {
        try {
            if (canUseExact(am)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        }
    }

    private fun pendingFor(ctx: Context, requestCode: Int, phase: String): PendingIntent =
        PendingIntent.getBroadcast(
            ctx,
            requestCode,
            Intent(ctx, PhaseReceiver::class.java).putExtra("phase", phase),
            FLAGS
        )

    fun schedule(ctx: Context, phase: String, hour: Int, minute: Int) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        setAlarm(am, cal.timeInMillis, pendingFor(ctx, phase.hashCode(), phase))
    }

    /** Reprogramme les 4 phases avec les horaires enregistrés. */
    fun scheduleAll(ctx: Context) {
        for (phase in PHASES) {
            val (h, m) = AutomationState.time(ctx, phase)
            schedule(ctx, phase, h, m)
        }
    }

    /** Palier de la rampe du crépuscule (remplace le Handler, qui mourait avec le processus). */
    fun scheduleDuskStep(ctx: Context, atMs: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        setAlarm(am, atMs, pendingFor(ctx, DUSK_STEP_REQUEST, "dusk_step"))
    }

    fun cancelDuskStep(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(pendingFor(ctx, DUSK_STEP_REQUEST, "dusk_step"))
    }
}