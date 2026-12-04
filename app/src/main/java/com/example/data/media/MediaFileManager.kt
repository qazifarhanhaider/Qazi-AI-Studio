package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MediaFileManager(private val context: Context) {

    private val studioRoot: File
        get() = File(context.filesDir, "qazi_studio").apply { mkdirs() }

    fun saveBitmap(projectId: String, fileName: String, bitmap: Bitmap): String {
        val dir = File(studioRoot, projectId.ifBlank { "shared" }).apply { mkdirs() }
        val file = File(dir, "$fileName.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return file.absolutePath
    }

    fun loadBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    fun getAudioFile(projectId: String, fileName: String): File {
        val dir = File(studioRoot, "${projectId.ifBlank { "shared" }}/audio").apply { mkdirs() }
        return File(dir, fileName)
    }

    fun getVideoFile(projectId: String, fileName: String): File {
        val dir = File(studioRoot, "${projectId.ifBlank { "shared" }}/video").apply { mkdirs() }
        return File(dir, fileName)
    }

    fun getExportFile(projectId: String, fileName: String): File {
        val dir = File(studioRoot, "exports/${projectId.ifBlank { "shared" }}").apply { mkdirs() }
        return File(dir, fileName)
    }

    suspend fun copyUriToLocalImage(uri: Uri, projectId: String, fileName: String): String? = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri) ?: return@withContext null
            val bmp = stream.use { BitmapFactory.decodeStream(it) } ?: return@withContext null
            saveBitmap(projectId, fileName, bmp)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun copyUriToLocalFile(uri: Uri, destination: File): Boolean = withContext(Dispatchers.IO) {
        try {
            destination.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destination).use { output ->
                    input.copyTo(output)
                }
            } != null
        } catch (_: Exception) {
            false
        }
    }

    suspend fun saveVideoToDeviceGallery(mp4File: File, displayName: String): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            if (!mp4File.exists()) return@withContext Result.failure(IllegalStateException("Exported MP4 file missing"))
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "$displayName.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/QaziAIStudio")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("MediaStore insert failed"))
            resolver.openOutputStream(uri)?.use { out ->
                mp4File.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildShareVideoIntent(mp4File: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", mp4File)
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
