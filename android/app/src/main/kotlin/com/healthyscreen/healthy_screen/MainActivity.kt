package com.healthyscreen.healthy_screen

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    companion object {
        private const val CHANNEL = "circadian/native"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
    }

    override fun onResume() {
        super.onResume()
        Thread {
            val c = applicationContext
            AlarmScheduler.scheduleAll(c)
            if (!AutomationState.isPaused(c) &&
                PhaseApplier.lastPhase(c) != AutomationState.currentPhase(c)
            ) {
                PhaseApplier.applyCurrent(c)
            }
        }.start()
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "canWriteSettings" -> {
                    result.success(Settings.System.canWrite(context))
                }
                "openWriteSettings" -> {
                    val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    try {
                        startActivity(intent)
                    } catch (_: Exception) {
                        startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS))
                    }
                    result.success(null)
                }
                "canScheduleExact" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
                        result.success(alarmManager.canScheduleExactAlarms())
                    } else {
                        result.success(true)
                    }
                }
                "openExactAlarmSettings" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:$packageName")
                        }
                        try {
                            startActivity(intent)
                        } catch (_: Exception) {
                            startActivity(Intent(Settings.ACTION_SETTINGS))
                        }
                    }
                    result.success(null)
                }
                "isIgnoringBatteryOptimizations" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                        result.success(pm.isIgnoringBatteryOptimizations(packageName))
                    } else {
                        result.success(true)
                    }
                }
                "openBatteryOptimizationSettings" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        try {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:$packageName")
                            }
                            startActivity(intent)
                        } catch (_: Exception) {
                            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    }
                    result.success(null)
                }
                "isHibernationExempt" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        result.success(packageManager.isAutoRevokeWhitelisted)
                    } else {
                        result.success(true)
                    }
                }
                "openHibernationSettings" -> {
                    try {
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Intent(Intent.ACTION_AUTO_REVOKE_PERMISSIONS).apply {
                                data = Uri.parse("package:$packageName")
                            }
                        } else {
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:$packageName")
                            }
                        }
                        startActivity(intent)
                    } catch (_: Exception) {
                        startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:$packageName")
                            }
                        )
                    }
                    result.success(null)
                }
                "saveSchedule" -> {
                    val args = call.arguments as? Map<*, *>
                    if (args != null) {
                        @Suppress("UNCHECKED_CAST")
                        val map = args as Map<String, Any>
                        ScheduleStore.saveConfig(context, map)

                        val sHour = (map["sunriseHour"] as? Number)?.toInt() ?: 7
                        val sMin = (map["sunriseMinute"] as? Number)?.toInt() ?: 0
                        AlarmScheduler.schedule(context, "sunrise", sHour, sMin)

                        val aHour = (map["afternoonHour"] as? Number)?.toInt() ?: 12
                        val aMin = (map["afternoonMinute"] as? Number)?.toInt() ?: 0
                        AlarmScheduler.schedule(context, "afternoon", aHour, aMin)

                        val suHour = (map["sunsetHour"] as? Number)?.toInt() ?: 19
                        val suMin = (map["sunsetMinute"] as? Number)?.toInt() ?: 0
                        AlarmScheduler.schedule(context, "sunset", suHour, suMin)

                        val nHour = (map["nightHour"] as? Number)?.toInt() ?: 22
                        val nMin = (map["nightMinute"] as? Number)?.toInt() ?: 0
                        AlarmScheduler.schedule(context, "night", nHour, nMin)
                    }
                    result.success(null)
                }
                "previewBrightness" -> {
                    val level = call.argument<Number>("level")?.toInt() ?: 50
                    PhaseApplier.previewBrightness(applicationContext, level)
                    result.success(null)
                }
                "restoreBrightness" -> {
                    PhaseApplier.restoreBrightness(applicationContext)
                    result.success(null)
                }
                "setPaused" -> {
                    val until = call.argument<Number>("untilMs")?.toLong() ?: 0L
                    Thread { PauseController.setPaused(applicationContext, until) }.start()
                    result.success(null)
                }
                "captureOriginalWallpaper" -> {
                    Thread {
                        val out = WallpaperStore.captureCurrentWallpaper(applicationContext)
                        runOnUiThread { result.success(out) }
                    }.start()
                }
                "applyPhaseNow" -> {
                    val phase = call.argument<String>("phase") ?: "night"
                    Thread {
                        WallpaperStore.captureCurrentWallpaperIfMissing(applicationContext)
                        PhaseApplier.apply(applicationContext, phase)
                    }.start()
                    result.success(null)
                }
                "getWallpapers" -> {
                    val slots = listOf("original", "sunrise", "afternoon", "sunset", "night")
                    result.success(slots.associateWith { WallpaperStore.get(applicationContext, it)?.absolutePath })
                }
                "importWallpaper" -> {
                    val slot = call.argument<String>("slot")
                    val path = call.argument<String>("path")
                    if (slot == null || path == null) {
                        result.error("ARGS", "slot ou path manquant", null)
                    } else {
                        Thread {
                            val out = try {
                                WallpaperStore.importImage(applicationContext, slot, path)
                            } catch (_: Exception) {
                                null
                            }
                            runOnUiThread { result.success(out) }
                        }.start()
                    }
                }
                "removeWallpaper" -> {
                    call.argument<String>("slot")?.let { WallpaperStore.remove(applicationContext, it) }
                    result.success(null)
                }
                "hasUsageAccess" -> {
                    result.success(UsageHelper.hasAccess(applicationContext))
                }
                "openUsageAccess" -> {
                    val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    try {
                        startActivity(intent)
                    } catch (_: Exception) {
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                    result.success(null)
                }
                "getScreenTime" -> {
                    Thread {
                        val data = try {
                            UsageHelper.weekly(applicationContext)
                        } catch (_: Exception) {
                            null
                        }
                        runOnUiThread { result.success(data) }
                    }.start()
                }
                "startFocus" -> {
                    val minutes = call.argument<Number>("minutes")?.toInt() ?: 25
                    val breakMin = call.argument<Number>("breakMinutes")?.toInt() ?: 0
                    val label = call.argument<String>("label") ?: "Focus"
                    FocusController.start(applicationContext, minutes, breakMin, label)
                    result.success(null)
                }
                "cancelFocus" -> {
                    FocusController.cancel(applicationContext)
                    result.success(null)
                }
                else -> {
                    result.notImplemented()
                }
            }
        }
    }
}