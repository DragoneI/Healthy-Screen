package com.healthyscreen.healthy_screen

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import java.util.Calendar

object UsageStatsHelper {
    fun canAccessUsageStats(ctx: Context): Boolean {
        val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                ctx.packageName
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                ctx.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

   @Suppress("UNCHECKED_CAST")
fun getTodayScreenTimeMinutes(ctx: Context): Long {
    if (!canAccessUsageStats(ctx)) return 0L
    return (UsageHelper.weekly(ctx)["daily"] as List<Int>).last().toLong()
   }
}