package io.legado.app.utils

import io.legado.app.R
import splitties.init.appCtx
import kotlin.math.abs

fun Long.toTimeAgo(): String {
    val curTime = System.currentTimeMillis()
    val time = this
    val seconds = abs(System.currentTimeMillis() - time) / 1000f
    val isPast = time < curTime

    val start = when {
        seconds < 60 -> appCtx.getString(R.string.x_infra_time_seconds, seconds.toInt())
        seconds < 3600 -> {
            val minutes = seconds / 60f
            appCtx.getString(R.string.x_infra_time_minutes, minutes.toInt())
        }
        seconds < 86400 -> {
            val hours = seconds / 3600f
            appCtx.getString(R.string.x_infra_time_hours, hours.toInt())
        }
        seconds < 604800 -> {
            val days = seconds / 86400f
            appCtx.getString(R.string.x_infra_time_days, days.toInt())
        }
        seconds < 2_628_000 -> {
            val weeks = seconds / 604800f
            appCtx.getString(R.string.x_infra_time_weeks, weeks.toInt())
        }
        seconds < 31_536_000 -> {
            val months = seconds / 2_628_000f
            appCtx.getString(R.string.x_infra_time_months, months.toInt())
        }
        else -> {
            val years = seconds / 31_536_000f
            appCtx.getString(R.string.x_infra_time_years, years.toInt())
        }
    }
    return appCtx.getString(
        if (isPast) R.string.x_infra_time_ago else R.string.x_infra_time_after,
        start
    )
}
