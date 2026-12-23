package com.sakana.timetable.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Base64
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

data class MultimodalAiConfig(
    val presetId: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
)

data class PreparedImages(
    val base64Jpegs: List<String>,
    val sourceDescription: String,
)

class MultimodalImportEngine(
    private val context: Context,
    baseHttpClient: OkHttpClient,
) {

    private val httpClient = baseHttpClient.newBuilder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun prepareImageFromUri(uri: Uri): Result<PreparedImages> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeScaledBitmap(uri, maxEdge = 1800)
                ?: throw IllegalArgumentException("无法读取图片文件")
            val b64 = bitmapToBase64Jpeg(bitmap, quality = 86)
            bitmap.recycle()
            PreparedImages(listOf(b64), "已选取 1 张课表图片")
        }
    }

    suspend fun preparePdfFromUri(uri: Uri, maxPages: Int = 4): Result<PreparedImages> = withContext(Dispatchers.IO) {
        runCatching {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw IllegalArgumentException("无法打开 PDF 文件")
            val encodedPages = mutableListOf<String>()
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pageCount = renderer.pageCount.coerceAtMost(maxPages)
                    if (pageCount == 0) throw IllegalArgumentException("PDF 文件没有可读取页面")
                    for (i in 0 until pageCount) {
                        renderer.openPage(i).use { page ->
                            val scale = 1600f / max(page.width, page.height).coerceAtLeast(1)
                            val w = (page.width * scale).roundToInt().coerceIn(400, 1800)
                            val h = (page.height * scale).roundToInt().coerceIn(400, 1800)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bmp)
                            canvas.drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            encodedPages.add(bitmapToBase64Jpeg(bmp, quality = 86))
                            bmp.recycle()
                        }
                    }
                }
            }
            PreparedImages(encodedPages, "已渲染 PDF 前 ${encodedPages.size} 页")
        }
    }

    suspend fun parseWithAi(
        config: MultimodalAiConfig,
        rawText: String,
        imagesBase64: List<String>,
        maxWeek: Int = 20,
    ): Result<List<ParsedCourseDraft>> = withContext(Dispatchers.IO) {
        try {
            val preset = AiProviderPresets.byId(config.presetId)
            val baseUrl = config.baseUrl.trim().trimEnd('/')
            if (baseUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("请填写 AI 接口 Base URL"))
            if (!preset.apiKeyOptional && config.apiKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("请先填写 API Key（或切换至「外部 AI / JSON」免 Key 导入）"))
            }
            if (config.model.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("请填写模型名称"))
            }
            if (imagesBase64.isEmpty() && rawText.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("请先选择课表图片/PDF 或粘贴教务文本"))
            }
            if (imagesBase64.isNotEmpty() && !preset.supportsVision) {
                return@withContext Result.failure(IllegalArgumentException("${preset.displayName} 预设默认仅支持文本，图片/PDF 请切换支持视觉的模型（如 OpenAI / Gemini / Claude / 智谱 GLM-4V / 通义千问 VL）"))
            }

            val aiReply = if (preset.isAnthropicNative || baseUrl.contains("anthropic.com", ignoreCase = true)) {
                callAnthropicMessages(baseUrl, config.apiKey, config.model, rawText, imagesBase64)
            } else {
                callOpenAiCompatible(baseUrl, config.apiKey, config.model, rawText, imagesBase64)
            }

            ImportJsonParser.parseCoursesFromText(aiReply, maxWeek)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        model: String,
        rawText: String,
        imagesBase64: List<String>,
    ): String {
        val url = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"

        val userContent = JsonArray().apply {
            val promptText = buildString {
                append(ImportJsonParser.STANDARD_IMPORT_PROMPT)
                if (rawText.isNotBlank()) {
                    append("\n\n以下是用户粘贴的教务文本/补充说明：\n")
                    append(rawText)
                }
            }
            add(JsonObject().apply {
                addProperty("type", "text")
                addProperty("text", promptText)
            })
            imagesBase64.forEach { b64 ->
                add(JsonObject().apply {
                    addProperty("type", "image_url")
                    add("image_url", JsonObject().apply {
                        addProperty("url", "data:image/jpeg;base64,$b64")
                    })
                })
            }
        }

        val bodyJson = JsonObject().apply {
            addProperty("model", model)
            addProperty("temperature", 0.1)
            add("messages", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "system")
                    addProperty("content", "你是精准的大学课程表提取器，只输出严格合法的 JSON。")
                })
                add(JsonObject().apply {
                    addProperty("role", "user")
                    if (imagesBase64.isEmpty()) {
                        addProperty("content", userContent[0].asJsonObject.get("text").asString)
                    } else {
                        add("content", userContent)
                    }
                })
            })
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Content-Type", "application/json")

        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val respText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("AI 接口返回错误 HTTP ${resp.code}：${respText.take(240)}")
            }
            val root = JsonParser.parseString(respText).asJsonObject
            val choices = root.getAsJsonArray("choices")
                ?: throw IllegalStateException("AI 响应缺少 choices 字段")
            val msg = choices[0].asJsonObject.getAsJsonObject("message")
            val contentEl = msg.get("content")
            return when {
                contentEl.isJsonPrimitive -> contentEl.asString
                contentEl.isJsonArray -> contentEl.asJsonArray.joinToString("\n") {
                    it.asJsonObject.get("text")?.asString.orEmpty()
                }
                else -> throw IllegalStateException("无法提取 AI 响应内容")
            }
        }
    }

    private fun callAnthropicMessages(
        baseUrl: String,
        apiKey: String,
        model: String,
        rawText: String,
        imagesBase64: List<String>,
    ): String {
        val url = if (baseUrl.endsWith("/messages")) baseUrl else "$baseUrl/messages"

        val contentArr = JsonArray().apply {
            imagesBase64.forEach { b64 ->
                add(JsonObject().apply {
                    addProperty("type", "image")
                    add("source", JsonObject().apply {
                        addProperty("type", "base64")
                        addProperty("media_type", "image/jpeg")
                        addProperty("data", b64)
                    })
                })
            }
            val promptText = buildString {
                append(ImportJsonParser.STANDARD_IMPORT_PROMPT)
                if (rawText.isNotBlank()) {
                    append("\n\n以下是用户粘贴的教务文本/补充说明：\n")
                    append(rawText)
                }
            }
            add(JsonObject().apply {
                addProperty("type", "text")
                addProperty("text", promptText)
            })
        }

        val bodyJson = JsonObject().apply {
            addProperty("model", model)
            addProperty("max_tokens", 4096)
            addProperty("temperature", 0.1)
            add("messages", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "user")
                    add("content", contentArr)
                })
            })
        }

        val req = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Content-Type", "application/json")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val respText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Claude 接口返回错误 HTTP ${resp.code}：${respText.take(240)}")
            }
            val root = JsonParser.parseString(respText).asJsonObject
            val blocks = root.getAsJsonArray("content")
                ?: throw IllegalStateException("Claude 响应缺少 content 字段")
            return blocks.joinToString("\n") { el ->
                val obj = el.asJsonObject
                if (obj.get("type")?.asString == "text") obj.get("text")?.asString.orEmpty() else ""
            }
        }
    }

    private fun decodeScaledBitmap(uri: Uri, maxEdge: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sampleSize = 1
        while (max(origW / sampleSize, origH / sampleSize) > maxEdge * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val largest = max(decoded.width, decoded.height)
        if (largest <= maxEdge) return decoded
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * ratio).roundToInt().coerceAtLeast(1),
            (decoded.height * ratio).roundToInt().coerceAtLeast(1),
            true
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap, quality: Int): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
