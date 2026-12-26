package com.jarvis.android.web

import android.net.Uri
import com.jarvis.android.feature.web.HtmlContentExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

data class WebSearchResultItem(
    val title: String,
    val snippet: String,
    val url: String,
    val source: String
)

data class WeatherReport(
    val locationName: String,
    val country: String,
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val humidityPercent: Int,
    val windSpeedKmh: Double,
    val conditionVi: String,
    val minTempC: Double?,
    val maxTempC: Double?,
    val rainChancePercent: Int?,
    val source: String = "Open-Meteo Live API"
) {
    fun toSummaryVi(): String {
        val range = if (minTempC != null && maxTempC != null) {
            " (Thấp nhất ${minTempC}°C / Cao nhất ${maxTempC}°C${rainChancePercent?.let { ", xác suất mưa $it%" } ?: ""})"
        } else ""
        return "Thời tiết tại $locationName ($country): $conditionVi, nhiệt độ ${temperatureC}°C (cảm giác như ${apparentTemperatureC}°C), độ ẩm $humidityPercent%, gió ${windSpeedKmh} km/h$range. [Nguồn: $source]"
    }
}

/**
 * Live Web Search, Webpage Content Reader, and Weather Service.
 * Never fabricates data: returns explicit connection/not-found errors when offline.
 */
@Singleton
class WebAndWeatherService @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun getWeather(locationQuery: String): Result<WeatherReport> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanLoc = locationQuery.trim().ifBlank { "Hanoi" }
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=${Uri.encode(cleanLoc)}&count=1&language=vi&format=json"
            val geoReq = Request.Builder().url(geoUrl).header("User-Agent", USER_AGENT).build()
            val geoBody = httpClient.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) error("Lỗi kết nối máy chủ định vị thời tiết (HTTP ${resp.code}).")
                resp.body?.string().orEmpty()
            }
            val geoRoot = json.parseToJsonElement(geoBody).jsonObject
            val firstMatch = geoRoot["results"]?.jsonArray?.firstOrNull()?.jsonObject
                ?: error("Không tìm thấy địa điểm '$cleanLoc' trên dữ liệu khí tượng.")

            val name = firstMatch["name"]?.jsonPrimitive?.content ?: cleanLoc
            val country = firstMatch["country"]?.jsonPrimitive?.content ?: ""
            val lat = firstMatch["latitude"]?.jsonPrimitive?.doubleOrNull ?: error("Thiếu tọa độ vĩ độ.")
            val lon = firstMatch["longitude"]?.jsonPrimitive?.doubleOrNull ?: error("Thiếu tọa độ kinh độ.")

            val forecastUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1"
            val wxReq = Request.Builder().url(forecastUrl).header("User-Agent", USER_AGENT).build()
            val wxBody = httpClient.newCall(wxReq).execute().use { resp ->
                if (!resp.isSuccessful) error("Lỗi kết nối dự báo thời tiết (HTTP ${resp.code}).")
                resp.body?.string().orEmpty()
            }
            val wxRoot = json.parseToJsonElement(wxBody).jsonObject
            val current = wxRoot["current"]?.jsonObject ?: error("Không có dữ liệu thời tiết hiện tại.")
            val daily = wxRoot["daily"]?.jsonObject

            val code = current["weather_code"]?.jsonPrimitive?.intOrNull ?: 0
            WeatherReport(
                locationName = name,
                country = country,
                temperatureC = current["temperature_2m"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                apparentTemperatureC = current["apparent_temperature"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                humidityPercent = current["relative_humidity_2m"]?.jsonPrimitive?.intOrNull ?: 0,
                windSpeedKmh = current["wind_speed_10m"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                conditionVi = mapWmoCodeVi(code),
                minTempC = daily?.get("temperature_2m_min")?.jsonArray?.firstOrNull()?.jsonPrimitive?.doubleOrNull,
                maxTempC = daily?.get("temperature_2m_max")?.jsonArray?.firstOrNull()?.jsonPrimitive?.doubleOrNull,
                rainChancePercent = daily?.get("precipitation_probability_max")?.jsonArray?.firstOrNull()?.jsonPrimitive?.intOrNull
            )
        }
    }

    suspend fun searchWeb(query: String): Result<List<WebSearchResultItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQ = query.trim()
            require(cleanQ.isNotBlank()) { "Từ khóa tìm kiếm trống." }
            val items = mutableListOf<WebSearchResultItem>()

            // 1. DuckDuckGo Instant Answer JSON
            runCatching {
                val ddgUrl = "https://api.duckduckgo.com/?q=${Uri.encode(cleanQ)}&format=json&no_html=1&skip_disambig=1"
                val req = Request.Builder().url(ddgUrl).header("User-Agent", USER_AGENT).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                        val abstractText = root["AbstractText"]?.jsonPrimitive?.content.orEmpty()
                        val abstractUrl = root["AbstractURL"]?.jsonPrimitive?.content.orEmpty()
                        val heading = root["Heading"]?.jsonPrimitive?.content.orEmpty()
                        if (abstractText.isNotBlank()) {
                            items.add(
                                WebSearchResultItem(
                                    title = heading.ifBlank { cleanQ },
                                    snippet = abstractText,
                                    url = abstractUrl.ifBlank { "https://duckduckgo.com/?q=${Uri.encode(cleanQ)}" },
                                    source = "DuckDuckGo Instant"
                                )
                            )
                        }
                        root["RelatedTopics"]?.jsonArray?.take(4)?.forEach { elem ->
                            val obj = elem as? kotlinx.serialization.json.JsonObject ?: return@forEach
                            val text = obj["Text"]?.jsonPrimitive?.content.orEmpty()
                            val firstUrl = obj["FirstURL"]?.jsonPrimitive?.content.orEmpty()
                            if (text.isNotBlank() && firstUrl.isNotBlank()) {
                                items.add(
                                    WebSearchResultItem(
                                        title = text.take(65),
                                        snippet = text,
                                        url = firstUrl,
                                        source = "DuckDuckGo"
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 2. Vietnamese & English Wikipedia OpenSearch / Query API
            for (lang in listOf("vi", "en")) {
                if (items.size >= 6) break
                runCatching {
                    val wikiUrl = "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=${Uri.encode(cleanQ)}&utf8=1&format=json&srlimit=3"
                    val req = Request.Builder().url(wikiUrl).header("User-Agent", USER_AGENT).build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                            val searchArr = root["query"]?.jsonObject?.get("search")?.jsonArray.orEmpty()
                            for (entry in searchArr) {
                                val obj = entry.jsonObject
                                val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
                                val rawSnippet = obj["snippet"]?.jsonPrimitive?.content.orEmpty()
                                val cleanSnippet = HtmlContentExtractor.extract(rawSnippet).plainText
                                if (title.isNotBlank()) {
                                    items.add(
                                        WebSearchResultItem(
                                            title = title,
                                            snippet = cleanSnippet,
                                            url = "https://$lang.wikipedia.org/wiki/${Uri.encode(title.replace(' ', '_'))}",
                                            source = "Wikipedia ($lang)"
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                error("Không nhận được kết quả trực tuyến cho '$cleanQ'. Hãy kiểm tra kết nối Internet.")
            }
            items.distinctBy { it.url }
        }
    }

    suspend fun readWebPage(url: String): Result<HtmlContentExtractor.ExtractedWebPage> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            val req = Request.Builder()
                .url(normalizedUrl)
                .header("User-Agent", USER_AGENT)
                .build()
            val html = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Không thể tải trang web (HTTP ${resp.code}).")
                resp.body?.string().orEmpty()
            }
            HtmlContentExtractor.extract(html, maxChars = 9000)
        }
    }

    private fun mapWmoCodeVi(code: Int): String = when (code) {
        0 -> "Trời quang đãng"
        1, 2 -> "Ít mây"
        3 -> "Nhiều mây"
        45, 48 -> "Có sương mù"
        51, 53, 55 -> "Mưa phùn nhẹ"
        61, 63, 65 -> "Có mưa"
        71, 73, 75 -> "Tuyết rơi"
        80, 81, 82 -> "Mưa rào"
        95, 96, 99 -> "Giông bão"
        else -> "Thời tiết thay đổi (mã $code)"
    }

    companion object {
        private const val USER_AGENT = "JARVIS-Android/0.1 (Personal Assistant; +https://github.com/Ghidra-0907/JARVIS-Android)"
    }
}
