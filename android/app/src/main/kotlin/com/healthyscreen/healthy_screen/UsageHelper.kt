package com.healthyscreen.healthy_screen

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.util.Log
import java.util.Calendar

object UsageHelper {

    // Sessions plus courtes : ignorées (lancements parasites, raccourcis, notifications)
    private const val MIN_SESSION_MS = 3_000L

    // Plafond d'une session fermée normalement
    private const val MAX_SESSION_MS = 4 * 3600_000L

    // Plafond de la session actuellement ouverte (écran allumé)
    private const val MAX_OPEN_SESSION_MS = 2 * 3600_000L

    @Suppress("DEPRECATION")
    fun hasAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName
            )
        } else {
            ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun mergedDurationMs(intervals: List<Pair<Long, Long>>): Long {
        if (intervals.isEmpty()) return 0L
        val sorted = intervals.sortedBy { it.first }
        var total = 0L
        var curStart = sorted[0].first
        var curEnd = sorted[0].second

        for (i in 1 until sorted.size) {
            val (s, e) = sorted[i]
            if (e <= curStart) continue
            if (s <= curEnd) {
                if (e > curEnd) curEnd = e
            } else {
                total += (curEnd - curStart).coerceAtLeast(0L)
                curStart = s
                curEnd = e
            }
        }
        total += (curEnd - curStart).coerceAtLeast(0L)
        return total
    }

    @Suppress("DEPRECATION")
    fun weekly(ctx: Context): Map<String, Any> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val pm = ctx.packageManager
        val power = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val now = System.currentTimeMillis()

        val bounds = LongArray(8)
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -6)
        }
        for (i in 0..7) {
            bounds[i] = c.timeInMillis
            c.add(Calendar.DAY_OF_YEAR, 1)
        }

        val home = pm
            .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName
        val excluded = setOf(
            ctx.packageName,
            home,
            "com.android.systemui",
            "android"
        )

        // On ne compte que les vraies applications (celles qui ont une icône de lancement),
        // comme le fait Bien-être numérique. Sécurité : si Android masque la liste des apps
        // (manifeste sans <queries>), on désactive ce filtre pour ne pas tout mettre à zéro.
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val filterLaunchable = pm.queryIntentActivities(launcherIntent, 0).size > 3
        val launchableCache = HashMap<String, Boolean>()
        fun isCounted(pkg: String): Boolean {
            if (!filterLaunchable) return true
            return launchableCache.getOrPut(pkg) { pm.getLaunchIntentForPackage(pkg) != null }
        }

        val dayIntervals = Array(7) { mutableListOf<Pair<Long, Long>>() }
        val appIntervalsToday = HashMap<String, MutableList<Pair<Long, Long>>>()

        fun recordInterval(pkg: String, rawStart: Long, rawEnd: Long, maxSpanMs: Long) {
            if (pkg in excluded || !isCounted(pkg)) return
            if (rawEnd - rawStart < MIN_SESSION_MS) return
            val clampedStart = maxOf(rawStart, bounds[0], rawEnd - maxSpanMs)
            val clampedEnd = minOf(rawEnd, now)
            if (clampedEnd <= clampedStart) return

            // Diagnostic : visible avec `adb logcat -s UsageHelper`
            if (clampedEnd >= bounds[6] && clampedEnd - clampedStart >= 60_000L) {
                Log.d(
                    "UsageHelper",
                    "$pkg ${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(clampedStart)}" +
                        " -> ${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(clampedEnd)}" +
                        " (${(clampedEnd - clampedStart) / 1000}s)"
                )
            }

            for (d in 0..6) {
                val a = maxOf(clampedStart, bounds[d])
                val b = minOf(clampedEnd, bounds[d + 1])
                if (b > a) {
                    dayIntervals[d].add(a to b)
                    if (d == 6) {
                        appIntervalsToday.getOrPut(pkg) { mutableListOf() }.add(a to b)
                    }
                }
            }
        }

        // Sessions ouvertes : clé = paquet + activité, valeur = (paquet, début)
        val open = HashMap<String, Pair<String, Long>>()

        // Apps apparues pendant que le téléphone était verrouillé (clé -> paquet)
        val lockedOpen = HashMap<String, String>()
        var locked = false

        // Diagnostic : événements bruts des apps suspectes (type 1 = ouverture, 2 = fermeture)
        val debugPkgs = setOf(
            "com.myos.camera",
            "com.google.android.googlequicksearchbox",
            "com.android.settings"
        )
        val evtFmt = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)

        fun closeAll(at: Long) {
            for ((_, v) in open) {
                recordInterval(v.first, v.second, at, MAX_SESSION_MS)
            }
            open.clear()
        }

        val events = usm.queryEvents(bounds[0], now)
        val e = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val pkg = e.packageName ?: continue
            val key = "$pkg/${e.className}"
            if (e.timeStamp >= bounds[6] && pkg in debugPkgs) {
                Log.d("UsageHelper", "EVT ${evtFmt.format(e.timeStamp)} type=${e.eventType} $pkg")
            }
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    // Un seul écran est au premier plan à la fois : dès qu'une app passe devant,
                    // toute session encore « ouverte » d'une autre app est terminée à cet instant
                    // (une fermeture manquée ne peut plus compter en parallèle).
                    val stale = open.filter { it.value.first != pkg }
                    for ((k, v) in stale) {
                        recordInterval(v.first, v.second, e.timeStamp, MAX_SESSION_MS)
                        open.remove(k)
                    }
                    lockedOpen.entries.removeAll { it.value != pkg }

                    if (locked) {
                        // Écran verrouillé (raccourci caméra, alarme...) : pas de l'usage volontaire
                        lockedOpen[key] = pkg
                    } else {
                        // Une seule app au premier plan à la fois : toute session d'une autre app
                        // encore « ouverte » est périmée (fermeture jamais reçue), on l'arrête ici.
                        val stale = open.entries.filter { it.value.first != pkg }
                        for (s in stale) {
                            recordInterval(s.value.first, s.value.second, e.timeStamp, MAX_SESSION_MS)
                            open.remove(s.key)
                        }
                        open[key] = pkg to e.timeStamp
                    }
                }
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    lockedOpen.remove(key)
                    val s = open.remove(key)
                    if (s != null) recordInterval(s.first, s.second, e.timeStamp, MAX_SESSION_MS)
                }
                // Écran éteint : plus aucune app n'est réellement utilisée
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    closeAll(e.timeStamp)
                    lockedOpen.clear()
                }
                UsageEvents.Event.KEYGUARD_SHOWN -> {
                    closeAll(e.timeStamp)
                    locked = true
                }
                UsageEvents.Event.KEYGUARD_HIDDEN -> {
                    // Déverrouillage : ce qui est apparu pendant le verrouillage est abandonné
                    lockedOpen.clear()
                    locked = false
                }
            }
        }

        // Session encore ouverte maintenant : uniquement si l'écran est allumé,
        // et uniquement pour l'app la plus récente. Toutes les autres sont des
        // restes périmés (c'était la cause des « 15 minutes » fantômes).
        if (power.isInteractive && open.isNotEmpty()) {
            val latest = open.values.maxByOrNull { it.second }
            if (latest != null) {
                recordInterval(latest.first, latest.second, now, MAX_OPEN_SESSION_MS)
            }
        }

        val perDayMin = (0..6).map { d ->
            val ms = mergedDurationMs(dayIntervals[d]).coerceAtMost(24 * 3600_000L)
            (ms / 60_000L).toInt()
        }

        val top = appIntervalsToday.entries
            .map { (pkg, list) ->
                val mins = (mergedDurationMs(list).coerceAtMost(24 * 3600_000L) / 60_000L).toInt()
                label(ctx, pkg) to mins
            }
            .filter { it.second >= 1 }
            .sortedByDescending { it.second }
            .take(8)
            .map { mapOf("name" to it.first, "minutes" to it.second) }

        return mapOf(
            "daily" to perDayMin,
            "top" to top
        )
    }

    private fun label(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) {
        pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }
}