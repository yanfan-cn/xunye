package io.legado.app.utils

import io.legado.app.R
import splitties.init.appCtx

fun formatReadDuration(millis: Long): String {
    val days = millis / (1000 * 60 * 60 * 24)
    val hours = millis % (1000 * 60 * 60 * 24) / (1000 * 60 * 60)
    val minutes = millis % (1000 * 60 * 60) / (1000 * 60)
    val seconds = millis % (1000 * 60) / 1000
    val d = if (days > 0) appCtx.getString(R.string.x_infra_read_duration_days, days) else ""
    val h = if (hours > 0) appCtx.getString(R.string.x_infra_read_duration_hours, hours) else ""
    val m = if (minutes > 0) appCtx.getString(R.string.x_infra_read_duration_minutes, minutes) else ""
    val s = if (seconds > 0) appCtx.getString(R.string.x_infra_read_duration_seconds, seconds) else ""
    return if ("$d$h$m$s".isBlank()) appCtx.getString(R.string.x_infra_read_duration_zero) else "$d$h$m$s"
}
