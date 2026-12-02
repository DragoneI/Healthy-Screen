package com.healthyscreen.healthy_screen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PhaseReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val phase = intent.getStringExtra("phase") ?: return
        val pending = goAsync()

        Thread {
            try {
                when (phase) {
                    // Fin d'une session focus : notification uniquement.
                    "focus_end" -> {
                        NotificationHelper.showFocusEnd(
                            ctx,
                            intent.getStringExtra("label") ?: "Focus",
                            intent.getIntExtra("break", 0)
                        )
                    }
                    // Fin d'une pause temporaire : on reprend et on réapplique la phase en cours.
                    "resume" -> PauseController.setPaused(ctx, 0L)

                    // Rappel différé ("Rappel dans 15 min").
                    "reminder" -> {
                        if (!AutomationState.isPaused(ctx)) NotificationHelper.showBedtime(ctx)
                    }
                    // Palier de la rampe du crépuscule.
                    "dusk_step" -> PhaseApplier.onDuskStep(ctx)

                    // Alarme de phase.
                    else -> {
                        // 1) Reprogramme toujours la prochaine alarme.
                        val (h, m) = AutomationState.time(ctx, phase)
                        AlarmScheduler.schedule(ctx, phase, h, m)

                        // 2) Applique la phase RÉELLE (rattrape une alarme arrivée en retard).
                        if (!AutomationState.isPaused(ctx)) {
                            val effective = AutomationState.currentPhase(ctx)
                            PhaseApplier.apply(ctx, effective)
                            NotificationHelper.showPhaseTransition(ctx, effective)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}