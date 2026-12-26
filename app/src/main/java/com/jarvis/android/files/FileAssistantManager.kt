package com.jarvis.android.files

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.jarvis.android.camera.CameraVisionAnalyzer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class JarvisNoteFile(
    val name: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val lastModified: Long
)

data class MediaFileEntry(
    val id: Long,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val contentUri: Uri
)

data class DocumentReadResult(
    val fileName: String,
    val mimeType: String,
    val pageCount: Int,
    val extractedText: String
)

/**
 * Storage Access Framework (SAF) & Sandboxed Workspace File Assistant.
 * Supports reading PDFs (via Android PdfRenderer + ML Kit OCR), reading text documents,
 * creating/renaming/copying/deleting/sharing notes, and searching device media safely.
 */
@Singleton
class FileAssistantManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val visionAnalyzer: CameraVisionAnalyzer
) {
    private val notesDir: File
        get() = File(context.filesDir, "notes").apply { if (!exists()) mkdirs() }

    suspend fun listWorkspaceNotes(): List<JarvisNoteFile> = withContext(Dispatchers.IO) {
        notesDir.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?.map {
                JarvisNoteFile(
                    name = it.name,
                    absolutePath = it.absolutePath,
                    sizeBytes = it.length(),
                    lastModified = it.lastModified()
                )
            }
            .orEmpty()
    }

    suspend fun createOrSaveNote(title: String, content: String): JarvisNoteFile = withContext(Dispatchers.IO) {
        val safeBase = title.trim()
            .replace(Regex("[^\\p{L}\\p{N}._-]+"), "_")
            .trim('_')
            .ifBlank {
                "jarvis_note_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            }
        val fileName = if (safeBase.endsWith(".txt") || safeBase.endsWith(".md")) safeBase else "$safeBase.txt"
        val target = File(notesDir, fileName)
        target.writeText(content, Charsets.UTF_8)
        JarvisNoteFile(target.name, target.absolutePath, target.length(), target.lastModified())
    }

    suspend fun readWorkspaceNote(fileName: String): String = withContext(Dispatchers.IO) {
        val target = File(notesDir, File(fileName).name)
        if (target.exists()) target.readText(Charsets.UTF_8) else ""
    }

    suspend fun renameWorkspaceNote(oldName: String, newName: String): Boolean = withContext(Dispatchers.IO) {
        val src = File(notesDir, File(oldName).name)
        if (!src.exists()) return@withContext false
        val safeNew = File(newName.trim()).name.let {
            if (it.contains('.')) it else "$it.txt"
        }
        val dst = File(notesDir, safeNew)
        src.renameTo(dst)
    }

    suspend fun copyWorkspaceNote(fileName: String): JarvisNoteFile? = withContext(Dispatchers.IO) {
        val src = File(notesDir, File(fileName).name)
        if (!src.exists()) return@withContext null
        val copyName = src.nameWithoutExtension + "_copy." + src.extension.ifBlank { "txt" }
        val dst = File(notesDir, copyName)
        src.copyTo(dst, overwrite = true)
        JarvisNoteFile(dst.name, dst.absolutePath, dst.length(), dst.lastModified())
    }

    suspend fun deleteWorkspaceNote(fileName: String): Boolean = withContext(Dispatchers.IO) {
        val target = File(notesDir, File(fileName).name)
        target.exists() && target.delete()
    }

    fun shareWorkspaceNote(fileName: String): Boolean {
        val target = File(notesDir, File(fileName).name)
        if (!target.exists()) return false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Chia sẻ tệp từ JARVIS")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        return true
    }

    fun shareSafUri(uri: Uri, mimeType: String = "*/*") {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Chia sẻ tài liệu")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun openSafUriExternally(uri: Uri, mimeType: String? = null): Boolean {
        val resolvedType = mimeType ?: context.contentResolver.getType(uri) ?: "*/*"
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, resolvedType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(viewIntent)
            true
        }.getOrDefault(false)
    }

    suspend fun renameSafDocument(uri: Uri, newDisplayName: String): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            DocumentsContract.renameDocument(context.contentResolver, uri, newDisplayName.trim())
        }.getOrNull()
    }

    suspend fun importSafDocumentToWorkspace(uri: Uri): JarvisNoteFile? = withContext(Dispatchers.IO) {
        runCatching {
            val (name, _) = queryUriMeta(uri)
            val dst = File(notesDir, File(name).name.ifBlank { "imported_${System.currentTimeMillis()}" })
            context.contentResolver.openInputStream(uri)?.use { input ->
                dst.outputStream().use { output -> input.copyTo(output) }
            }
            JarvisNoteFile(dst.name, dst.absolutePath, dst.length(), dst.lastModified())
        }.getOrNull()
    }

    /**
     * Reads PDF (via Android PdfRenderer + ML Kit OCR across pages), Image (via OCR),
     * or Text/Markdown/JSON/CSV documents selected by the user via Storage Access Framework.
     */
    suspend fun readSafDocument(uri: Uri, maxPdfPages: Int = 5): Result<DocumentReadResult> = withContext(Dispatchers.IO) {
        runCatching {
            val (displayName, _) = queryUriMeta(uri)
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()

            when {
                mime.contains("pdf") || displayName.lowercase().endsWith(".pdf") -> {
                    val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                        ?: error("Không thể mở tệp PDF.")
                    pfd.use { descriptor ->
                        PdfRenderer(descriptor).use { renderer ->
                            val totalPages = renderer.pageCount
                            val pagesToRead = minOf(totalPages, maxPdfPages)
                            val sb = StringBuilder()
                            for (pageIndex in 0 until pagesToRead) {
                                renderer.openPage(pageIndex).use { page ->
                                    val bmpWidth = (page.width * 2).coerceIn(600, 1800)
                                    val bmpHeight = (page.height * 2).coerceIn(800, 2400)
                                    val bmp = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
                                    bmp.eraseColor(android.graphics.Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    val pageText = visionAnalyzer.extractOcrFromBitmap(bmp)
                                    bmp.recycle()
                                    sb.appendLine("--- Trang ${pageIndex + 1}/$totalPages ---")
                                    sb.appendLine(pageText.ifBlank { "[Trang không có văn bản OCR]" })
                                }
                            }
                            DocumentReadResult(
                                fileName = displayName,
                                mimeType = "application/pdf",
                                pageCount = totalPages,
                                extractedText = sb.toString().trim()
                            )
                        }
                    }
                }

                mime.startsWith("image/") -> {
                    val vision = visionAnalyzer.analyzeUriOffline(uri)
                    DocumentReadResult(
                        fileName = displayName,
                        mimeType = mime,
                        pageCount = 1,
                        extractedText = vision.toVietnameseSummary()
                    )
                }

                else -> {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText().take(25_000)
                    }.orEmpty()
                    DocumentReadResult(
                        fileName = displayName,
                        mimeType = mime.ifBlank { "text/plain" },
                        pageCount = 1,
                        extractedText = text
                    )
                }
            }
        }
    }

    suspend fun searchDeviceFiles(query: String, category: String = "all"): List<MediaFileEntry> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MediaFileEntry>()
        // Include workspace notes matching query
        val normQ = query.trim().lowercase()
        listWorkspaceNotes()
            .filter { normQ.isBlank() || it.name.lowercase().contains(normQ) }
            .forEachIndexed { idx, note ->
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(note.absolutePath))
                results.add(
                    MediaFileEntry(
                        id = -1000L - idx,
                        displayName = note.name,
                        mimeType = "text/plain",
                        sizeBytes = note.sizeBytes,
                        contentUri = uri
                    )
                )
            }

        // Query MediaStore Downloads / Images / Videos if accessible
        val collection = when (category.lowercase()) {
            "images" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            "videos" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Files.getContentUri("external")
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE
        )
        val selection = if (normQ.isNotBlank()) "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" else null
        val args = if (normQ.isNotBlank()) arrayOf("%$normQ%") else null

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                args,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                while (cursor.moveToNext() && results.size < 35) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    val mime = cursor.getString(mimeCol) ?: "application/octet-stream"
                    val size = cursor.getLong(sizeCol)
                    val contentUri = Uri.withAppendedPath(collection, id.toString())
                    results.add(MediaFileEntry(id, name, mime, size, contentUri))
                }
            }
        }
        results
    }

    private fun queryUriMeta(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment ?: "document"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = c.getString(nameIdx) ?: name
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }
}
