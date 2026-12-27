package com.homecore.taskcart.media.clip

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.InputStream
import java.util.concurrent.CancellationException

object ClipStorageHelper {

    private const val GALLERY_FOLDER = "HomeCore Clips"
    private const val BUFFER_BYTES = 64 * 1024

    fun saveStreamToGallery(
        context: Context,
        fileName: String,
        expectedBytes: Long,
        inputStream: InputStream,
        onProgress: (bytesWritten: Long, totalBytes: Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): SavedClipResult {
        val resolver = context.contentResolver
        val safeName = if (fileName.endsWith(".mp4", ignoreCase = true)) fileName else "$fileName.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$GALLERY_FOLDER")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Não foi possível criar arquivo na Galeria")

        var totalWritten = 0L
        try {
            val out = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("Não foi possível abrir saída na Galeria")
            out.use { stream ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    if (isCancelled()) throw CancellationException("Exportação cancelada")
                    val read = inputStream.read(buffer)
                    if (read == -1) break
                    stream.write(buffer, 0, read)
                    totalWritten += read
                    onProgress(totalWritten, expectedBytes)
                }
                stream.flush()
            }
            if (totalWritten <= 0L) {
                throw IllegalStateException("Arquivo de vídeo vazio")
            }
            val finalizeValues = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(uri, finalizeValues, null, null)
            return SavedClipResult(
                uriString = uri.toString(),
                fileName = safeName,
                sizeBytes = totalWritten
            )
        } catch (err: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw err
        }
    }

    fun saveFileToGallery(
        context: Context,
        fileName: String,
        sourceFile: File,
        onProgress: (bytesWritten: Long, totalBytes: Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): SavedClipResult {
        val total = sourceFile.length().coerceAtLeast(0L)
        return sourceFile.inputStream().use { input ->
            saveStreamToGallery(
                context = context,
                fileName = fileName,
                expectedBytes = total,
                inputStream = input,
                onProgress = onProgress,
                isCancelled = isCancelled
            )
        }
    }

    fun shareSavedClip(context: Context, uriString: String): Boolean {
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Compartilhar trecho").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun openSavedClip(context: Context, uriString: String): Boolean {
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
