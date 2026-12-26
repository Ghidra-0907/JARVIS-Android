package com.jarvis.android.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class LocalVisionResult(
    val detectedLabels: List<Pair<String, Float>> = emptyList(),
    val ocrText: String = "",
    val qrCodes: List<String> = emptyList()
) {
    fun toVietnameseSummary(): String {
        val sb = StringBuilder()
        if (detectedLabels.isNotEmpty()) {
            val formatted = detectedLabels.joinToString(", ") { (label, conf) ->
                "$label (${(conf * 100).toInt()}%)"
            }
            sb.appendLine("• Nhận diện vật thể/bối cảnh (On-device): $formatted")
        }
        if (qrCodes.isNotEmpty()) {
            sb.appendLine("• Mã QR / Barcode phát hiện: ${qrCodes.joinToString(" | ")}")
        }
        if (ocrText.isNotBlank()) {
            sb.appendLine("• Văn bản OCR đọc được:\n$ocrText")
        }
        if (sb.isEmpty()) {
            sb.append("Chưa phát hiện chữ viết, mã QR hoặc vật thể rõ nét trong khung hình.")
        }
        return sb.toString().trim()
    }
}

/**
 * On-device ML Kit Vision Engine (OCR, QR/Barcode, Object Labeling) + safe image preparation
 * for user-approved Multimodal AI Q&A / Translation.
 * Never captures or uploads images automatically.
 */
@Singleton
class CameraVisionAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val barcodeScanner by lazy {
        BarcodeScanning.getClient()
    }
    private val imageLabeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.55f)
                .build()
        )
    }

    suspend fun analyzeBitmapOffline(bitmap: Bitmap): LocalVisionResult = withContext(Dispatchers.Default) {
        val image = InputImage.fromBitmap(bitmap, 0)
        runLocalPipelines(image)
    }

    suspend fun analyzeUriOffline(uri: Uri): LocalVisionResult = withContext(Dispatchers.IO) {
        val image = InputImage.fromFilePath(context, uri)
        runLocalPipelines(image)
    }

    suspend fun extractOcrFromBitmap(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        val image = InputImage.fromBitmap(bitmap, 0)
        runCatching { textRecognizer.process(image).await().text.trim() }.getOrDefault("")
    }

    private suspend fun runLocalPipelines(image: InputImage): LocalVisionResult {
        val labels = runCatching {
            imageLabeler.process(image).await()
                .take(6)
                .map { it.text to it.confidence }
        }.getOrDefault(emptyList())

        val ocr = runCatching {
            textRecognizer.process(image).await().text.trim()
        }.getOrDefault("")

        val barcodes = runCatching {
            barcodeScanner.process(image).await()
                .mapNotNull { it.rawValue?.trim() }
                .filter { it.isNotBlank() }
        }.getOrDefault(emptyList())

        return LocalVisionResult(
            detectedLabels = labels,
            ocrText = ocr,
            qrCodes = barcodes
        )
    }

    suspend fun loadBitmapFromUri(uri: Uri, maxDimension: Int = 1024): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > maxDimension || boundsOpts.outHeight / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        }.getOrNull()
    }

    fun encodeBitmapToBase64Jpeg(bitmap: Bitmap, maxDimension: Int = 1024): String {
        val ratio = minOf(
            maxDimension.toFloat() / bitmap.width.coerceAtLeast(1),
            maxDimension.toFloat() / bitmap.height.coerceAtLeast(1),
            1.0f
        )
        val scaled = if (ratio < 1.0f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
