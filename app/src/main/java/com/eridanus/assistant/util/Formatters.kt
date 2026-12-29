package com.eridanus.assistant.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow

object Formatters {

    fun splitByMessageDelimiters(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val rawParts = when {
            text.contains("||") -> text.split("||")
            text.contains("\n\n") -> text.split("\n\n")
            else -> listOf(text)
        }
        return rawParts.map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val idx = floor(ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes.toDouble() / 1024.0.pow(idx.toDouble())
        return if (idx >= 2) String.format(Locale.US, "%.1f %s", value, units[idx])
        else String.format(Locale.US, "%.0f %s", value, units[idx])
    }

    fun formatCompact(value: Long): String {
        if (value <= 0L) return "0"
        return when {
            value >= 1_000_000L -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
            value >= 10_000L -> String.format(Locale.US, "%.1fk", value / 1_000.0)
            else -> String.format(Locale.US, "%,d", value)
        }
    }

    fun formatDuration(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0L)
        if (s < 60L) return "${s}s"
        val m = s / 60L
        if (m < 60L) return "${m}m ${s % 60L}s"
        val h = m / 60L
        if (h < 24L) return "${h}h ${m % 60L}m"
        val d = h / 24L
        return "${d}d ${h % 24L}h"
    }

    fun formatShortTime(epochSec: Long): String {
        if (epochSec <= 0L) return ""
        val millis = if (epochSec > 10_000_000_000L) epochSec else epochSec * 1000L
        val target = Date(millis)
        val now = Date()
        val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        if (dayFmt.format(target) == dayFmt.format(now)) {
            return SimpleDateFormat("HH:mm", Locale.getDefault()).format(target)
        }
        val yesterday = Date(now.time - 86_400_000L)
        if (dayFmt.format(target) == dayFmt.format(yesterday)) {
            return "昨天"
        }
        return SimpleDateFormat("MM/dd", Locale.getDefault()).format(target)
    }

    fun formatChatDividerTime(epochSec: Long): String {
        if (epochSec <= 0L) return ""
        val millis = if (epochSec > 10_000_000_000L) epochSec else epochSec * 1000L
        val target = Date(millis)
        val now = Date()
        val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val hm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(target)
        if (dayFmt.format(target) == dayFmt.format(now)) return hm
        val yesterday = Date(now.time - 86_400_000L)
        if (dayFmt.format(target) == dayFmt.format(yesterday)) return "昨天 $hm"
        return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(target)
    }

    fun formatDateTime(epochSec: Long): String {
        if (epochSec <= 0L) return ""
        val millis = if (epochSec > 10_000_000_000L) epochSec else epochSec * 1000L
        return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
    }

    fun permLabel(level: Int): String = when {
        level >= 999 -> "主人 · $level"
        level >= 10 -> "管理员 · $level"
        level >= 4 -> "信任 · $level"
        level >= 1 -> "已授权 · $level"
        else -> "普通 · $level"
    }

    fun recurLabel(recurType: String?): String = when (recurType?.lowercase(Locale.ROOT)) {
        null, "", "once" -> "单次"
        "daily" -> "每天"
        "workday" -> "工作日"
        "weekend" -> "周末"
        "weekly" -> "每周"
        "interval" -> "定时间隔"
        else -> recurType
    }

    fun isSensitiveKey(key: String): Boolean {
        val lower = key.lowercase(Locale.ROOT)
        return listOf("api_key", "api_keys", "token", "secret", "password", "cookie")
            .any { lower.contains(it) }
    }

    fun validateNumeric(raw: String, expectInteger: Boolean): Pair<Number?, String?> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null to "数值不能为空"
        return if (expectInteger) {
            val l = trimmed.toLongOrNull()
            if (l == null) null to "该字段要求整数 (int)" else l to null
        } else {
            val d = trimmed.toDoubleOrNull()
            if (d == null || !d.isFinite()) null to "请输入合法数字" else d to null
        }
    }
}
