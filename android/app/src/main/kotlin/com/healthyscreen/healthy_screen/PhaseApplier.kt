package com.healthyscreen.healthy_screen

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.Settings
import java.util.Calendar
import kotlin.math.roundToInt

object PhaseApplier {
    private const val NATIVE_PREFS = "healthy_screen_native"
    private const val KEY_PREV_MODE = "prev_brightness_mode"
    private const val KEY_PREV_LEVEL = "prev_brightness_level"
    private const val KEY_LAST_PHASE = "last_phase"

    private const val MORNING_LEVEL = 20
    private const val AFTERNOON_LEVEL = 115
    private const val MAX_LEVEL = 140

    // Pas de la rampe : >= 10 min pour rester fiable en Doze.
    private const val DUSK_STEP_MS = 10 * 60_000L
    private const val DAY_MS = 24 * 60 * 60_000L

    /** Luminosité de nuit = valeur du curseur (au lieu de la constante 3). */
    private fun nightLevel(ctx: Context): Int =
        AutomationState.nightBrightness(ctx).coerceIn(1, MAX_LEVEL)

    fun lastPhase(ctx: Context): String =
        ctx.getSharedPreferences(NATIVE_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST_PHASE, "") ?: ""

    fun apply(ctx: Context, phase: String) {
        val appCtx = ctx.applicationContext
        AlarmScheduler.cancelDuskStep(appCtx)
        appCtx.getSharedPreferences(NATIVE_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_PHASE, phase).apply()
        setWallpaper(appCtx, phase)

        when (phase) {
            "night" -> setManualBrightness(appCtx, nightLevel(appCtx))
            "sunrise" -> setManualBrightness(appCtx, MORNING_LEVEL)
            "afternoon", "day" -> setManualBrightness(appCtx, AFTERNOON_LEVEL)
            "sunset" -> applyDuskStep(appCtx)
        }
    }

    fun applyCurrent(ctx: Context) = apply(ctx, AutomationState.currentPhase(ctx))

    // ---------- Rampe du crépuscule (par alarmes, indépendante du processus) ----------

    private fun todayAt(hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** Appelé par PhaseReceiver ("dusk_step") : continue seulement si on est bien au crépuscule. */
    fun onDuskStep(ctx: Context) {
        if (AutomationState.isPaused(ctx)) return
        if (AutomationState.currentPhase(ctx) != "sunset") return
        applyDuskStep(ctx.applicationContext)
    }

    fun applyDuskStep(ctx: Context) {
        val (sh, sm) = AutomationState.time(ctx, "sunset")
        val (nh, nm) = AutomationState.time(ctx, "night")

        val now = System.currentTimeMillis()
        val startMs = todayAt(sh, sm)
        var endMs = todayAt(nh, nm)
        if (endMs <= startMs) endMs += DAY_MS
        val totalMs = (endMs - startMs).coerceAtLeast(60_000L)

        val t = ((now - startMs).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        val eased = t * t * (3f - 2f * t)
        val target = nightLevel(ctx)
        val level = (AFTERNOON_LEVEL + (target - AFTERNOON_LEVEL) * eased)
            .roundToInt()
            .coerceIn(1, MAX_LEVEL)
        setManualBrightness(ctx, level)

        val next = now + DUSK_STEP_MS
        if (t < 1f && next < endMs && AutomationState.currentPhase(ctx) == "sunset") {
            AlarmScheduler.scheduleDuskStep(ctx, next)
        }
    }

    // ---------- Pause / restauration ----------

    fun release(ctx: Context) {
        ctx.getSharedPreferences(NATIVE_PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_LAST_PHASE).apply()
        AlarmScheduler.cancelDuskStep(ctx)
        try {
            val original = WallpaperStore.get(ctx, "original")
                ?.let { BitmapFactory.decodeFile(it.absolutePath) }
            if (original != null) {
                setBitmapEverywhere(ctx, original)
            } else {
                val wm = WallpaperManager.getInstance(ctx)
                if (Build.VERSION.SDK_INT >= 24) {
                    wm.clear(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
                } else {
                    wm.clear()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        restoreBrightness(ctx)
    }

    fun previewBrightness(ctx: Context, level: Int) {
        setManualBrightness(ctx, level.coerceIn(1, MAX_LEVEL))
    }

    // ---------- Fond d'écran ----------

    /** Phase -> fond, avec replis ; en dernier recours le fond "original". */
    private fun wallpaperFor(ctx: Context, phase: String) =
        (when (phase) {
            "sunrise" -> listOf("sunrise")
            "afternoon", "day" -> listOf("afternoon", "sunrise")
            "sunset" -> listOf("sunset", "afternoon", "sunrise")
            else -> listOf("night")
        } + "original").firstNotNullOfOrNull { WallpaperStore.get(ctx, it) }

    private fun setWallpaper(ctx: Context, phase: String) {
        try {
            val m = ctx.resources.displayMetrics
            val file = wallpaperFor(ctx, phase) ?: return
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return
            setBitmapEverywhere(ctx, WallpaperStore.coverCrop(bmp, m.widthPixels, m.heightPixels))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun setBitmapEverywhere(ctx: Context, bmp: Bitmap) {
        val wm = WallpaperManager.getInstance(ctx)
        if (Build.VERSION.SDK_INT >= 24) {
            wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        } else {
            wm.setBitmap(bmp)
        }
    }

    // ---------- Luminosité ----------

    private fun backupBrightnessIfNeeded(ctx: Context) {
        val sp = ctx.getSharedPreferences(NATIVE_PREFS, Context.MODE_PRIVATE)
        if (sp.contains(KEY_PREV_MODE)) return
        val cr = ctx.contentResolver
        val mode = Settings.System.getInt(
            cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        )
        val level = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 100)
        sp.edit().putInt(KEY_PREV_MODE, mode).putInt(KEY_PREV_LEVEL, level).commit()
    }

    private fun setManualBrightness(ctx: Context, level: Int) {
        if (!Settings.System.canWrite(ctx)) return
        val cr = ctx.contentResolver
        try {
            backupBrightnessIfNeeded(ctx)
            Settings.System.putInt(
                cr,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, level.coerceIn(1, MAX_LEVEL))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun restoreBrightness(ctx: Context) {
        AlarmScheduler.cancelDuskStep(ctx)
        if (!Settings.System.canWrite(ctx)) return
        val cr = ctx.contentResolver
        val sp = ctx.getSharedPreferences(NATIVE_PREFS, Context.MODE_PRIVATE)
        try {
            if (sp.contains(KEY_PREV_MODE)) {
                val mode = sp.getInt(KEY_PREV_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
                val level = sp.getInt(KEY_PREV_LEVEL, 100).coerceIn(1, MAX_LEVEL)
                if (mode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) {
                    Settings.System.putInt(
                        cr,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                    )
                } else {
                    Settings.System.putInt(
                        cr,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                    )
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, level)
                }
                sp.edit().remove(KEY_PREV_MODE).remove(KEY_PREV_LEVEL).commit()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}