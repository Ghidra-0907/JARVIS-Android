package com.jarvis.android.feature

import com.jarvis.android.core.model.IntentCategory
import com.jarvis.android.feature.automation.AutomationCondition
import com.jarvis.android.feature.automation.BuiltInScenarios
import com.jarvis.android.feature.intent.IntentAnalyzer
import com.jarvis.android.feature.web.HtmlContentExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntentAndAutomationTest {

    private val analyzer = IntentAnalyzer()

    @Test
    fun `recognizes open app and youtube conversational follow-up`() {
        val first = analyzer.analyze("JARVIS, mở YouTube")
        assertEquals(IntentCategory.OPEN_APP, first.category)
        assertEquals("open_app", first.suggestedTools.first().toolName)
        assertEquals("YouTube", first.suggestedTools.first().arguments["query"])

        val followUp = analyzer.analyze(
            rawQuery = "Tìm video về AI",
            lastActiveAppQuery = "YouTube",
            lastIntent = IntentCategory.OPEN_APP
        )
        assertEquals(IntentCategory.SEARCH, followUp.category)
        assertEquals("search_youtube", followUp.suggestedTools.first().toolName)
        assertEquals("AI", followUp.suggestedTools.first().arguments["query"])
    }

    @Test
    fun `recognizes gaming preparation multi-step scenario for Delta Force`() {
        val res = analyzer.analyze("JARVIS, chuẩn bị cho tôi chơi Delta Force")
        assertEquals(IntentCategory.AUTOMATION, res.category)
        val toolNames = res.suggestedTools.map { it.toolName }
        assertTrue(toolNames.contains("get_system_status"))
        assertTrue(toolNames.contains("open_dnd_or_toggle"))
        assertTrue(toolNames.contains("open_app"))
        val openCall = res.suggestedTools.first { it.toolName == "open_app" }
        assertEquals("Delta Force", openCall.arguments["query"])
    }

    @Test
    fun `recognizes flashlight volume weather and camera vision commands`() {
        val flashOn = analyzer.analyze("Bật đèn pin")
        assertEquals("toggle_flashlight", flashOn.suggestedTools.first().toolName)
        assertEquals("true", flashOn.suggestedTools.first().arguments["enabled"])

        val flashOff = analyzer.analyze("Tắt đèn pin")
        assertEquals("false", flashOff.suggestedTools.first().arguments["enabled"])

        val vol = analyzer.analyze("Tăng âm lượng lên 85%")
        assertEquals("set_volume", vol.suggestedTools.first().toolName)
        assertEquals("85", vol.suggestedTools.first().arguments["levelPercent"])

        val weather = analyzer.analyze("Thời tiết tại Đà Nẵng")
        assertEquals(IntentCategory.SEARCH, weather.category)
        assertEquals("get_weather", weather.suggestedTools.first().toolName)

        val vision = analyzer.analyze("JARVIS, đây là vật gì?")
        assertEquals(IntentCategory.CAMERA_VISION, vision.category)
        assertEquals("open_camera_vision", vision.suggestedTools.first().toolName)
    }

    @Test
    fun `html content extractor strips scripts and decodes entities`() {
        val html = """
            <html>
            <head><title>JARVIS &amp; Snapdragon 8 Elite</title><style>.hidden{display:none}</style></head>
            <body>
                <script>alert('xss');</script>
                <h1>Hệ thống điều hành AI</h1>
                <p>Tối ưu hóa cho &quot;Xiaomi 15 Global&quot;.</p>
            </body>
            </html>
        """.trimIndent()

        val extracted = HtmlContentExtractor.extract(html)
        assertEquals("JARVIS & Snapdragon 8 Elite", extracted.title)
        assertFalse(extracted.plainText.contains("alert"))
        assertTrue(extracted.plainText.contains("Hệ thống điều hành AI"))
        assertTrue(extracted.plainText.contains("\"Xiaomi 15 Global\""))
    }

    @Test
    fun `automation condition blocks low unplugged battery and allows when charging`() {
        val cond = AutomationCondition(minBatteryPercent = 20)
        val (blockedOk, reason) = BuiltInScenarios.checkCondition(cond, batteryPercent = 12, isCharging = false, isWifiConnected = true)
        assertFalse(blockedOk)
        assertTrue(!reason.isNullOrBlank())

        val (chargingOk, _) = BuiltInScenarios.checkCondition(cond, batteryPercent = 12, isCharging = true, isWifiConnected = true)
        assertTrue(chargingOk)
    }
}
