package com.eridanus.assistant.util

import com.eridanus.assistant.data.ConfigManager
import com.eridanus.assistant.ui.ImageSaveHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersTest {

    @Test
    fun splitByMessageDelimitersHandlesPipeAndDoubleNewline() {
        assertEquals(emptyList<String>(), Formatters.splitByMessageDelimiters("   "))
        assertEquals(listOf("第一句", "第二句"), Formatters.splitByMessageDelimiters("第一句 || 第二句 || "))
        assertEquals(listOf("段落一", "段落二"), Formatters.splitByMessageDelimiters("段落一\n\n段落二"))
        assertEquals(listOf("单句回复"), Formatters.splitByMessageDelimiters("  单句回复  "))
    }

    @Test
    fun formatBytesFormatsAllUnits() {
        assertEquals("0 B", Formatters.formatBytes(0))
        assertEquals("512 B", Formatters.formatBytes(512))
        assertEquals("2 KB", Formatters.formatBytes(2048))
        assertEquals("1.5 MB", Formatters.formatBytes((1.5 * 1024 * 1024).toLong()))
        assertEquals("1.0 GB", Formatters.formatBytes(1024L * 1024L * 1024L))
    }

    @Test
    fun formatCompactHandlesLargeCounts() {
        assertEquals("0", Formatters.formatCompact(0))
        assertEquals("9,520", Formatters.formatCompact(9520))
        assertEquals("12.5k", Formatters.formatCompact(12500))
        assertEquals("6.37M", Formatters.formatCompact(6_372_083))
    }

    @Test
    fun formatDurationHandlesSecondsMinutesHoursDays() {
        assertEquals("45s", Formatters.formatDuration(45))
        assertEquals("3m 5s", Formatters.formatDuration(185))
        assertEquals("2h 10m", Formatters.formatDuration(2 * 3600 + 10 * 60))
        assertEquals("1d 3h", Formatters.formatDuration(27 * 3600))
    }

    @Test
    fun permAndRecurLabelsMatchConventions() {
        assertTrue(Formatters.permLabel(999).startsWith("主人"))
        assertTrue(Formatters.permLabel(10).startsWith("管理员"))
        assertTrue(Formatters.permLabel(5).startsWith("信任"))
        assertTrue(Formatters.permLabel(1).startsWith("已授权"))
        assertTrue(Formatters.permLabel(0).startsWith("普通"))

        assertEquals("单次", Formatters.recurLabel("once"))
        assertEquals("每天", Formatters.recurLabel("daily"))
        assertEquals("工作日", Formatters.recurLabel("workday"))
        assertEquals("周末", Formatters.recurLabel("weekend"))
        assertEquals("每周", Formatters.recurLabel("weekly"))
        assertEquals("定时间隔", Formatters.recurLabel("interval"))
    }

    @Test
    fun sensitiveKeyDetectionAndNumericValidation() {
        assertTrue(Formatters.isSensitiveKey("openai_api_key"))
        assertTrue(Formatters.isSensitiveKey("bot_token"))
        assertTrue(Formatters.isSensitiveKey("password"))
        assertTrue(Formatters.isSensitiveKey("qzone_cookie"))
        assertFalse(Formatters.isSensitiveKey("model_name"))

        val (intVal, intErr) = Formatters.validateNumeric("42", expectInteger = true)
        assertEquals(42L, intVal)
        assertNull(intErr)

        val (badInt, badIntErr) = Formatters.validateNumeric("3.14", expectInteger = true)
        assertNull(badInt)
        assertNotNull(badIntErr)

        val (floatVal, floatErr) = Formatters.validateNumeric("0.75", expectInteger = false)
        assertEquals(0.75, floatVal!!.toDouble(), 1e-6)
        assertNull(floatErr)

        val (emptyVal, emptyErr) = Formatters.validateNumeric("  ", expectInteger = false)
        assertNull(emptyVal)
        assertNotNull(emptyErr)
    }

    @Test
    fun configManagerNormalizesUrls() {
        assertEquals("http://192.168.1.50:5007", ConfigManager.normalizeServerUrl("192.168.1.50:5007/"))
        assertEquals("https://bot.example.com", ConfigManager.normalizeServerUrl("  https://bot.example.com/// "))
        assertEquals("", ConfigManager.normalizeServerUrl("   "))
    }

    @Test
    fun imageSaveHelperDetectsMimeTypes() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals("image/png" to ".png", ImageSaveHelper.detectMimeAndExt(pngHeader))

        val jpgHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertEquals("image/jpeg" to ".jpg", ImageSaveHelper.detectMimeAndExt(jpgHeader))

        val gifHeader = "GIF89a".toByteArray()
        assertEquals("image/gif" to ".gif", ImageSaveHelper.detectMimeAndExt(gifHeader))

        val webpHeader = "RIFF1234WEBP".toByteArray()
        assertEquals("image/webp" to ".webp", ImageSaveHelper.detectMimeAndExt(webpHeader))
    }
}
