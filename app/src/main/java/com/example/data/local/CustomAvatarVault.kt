package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.data.model.PersonaAssets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class DefaultGalleryPhoto(
    val key: String,
    val label: String,
    val drawableResId: Int,
    val styleTag: String
)

data class CustomGalleryPhoto(
    val filePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

object CustomAvatarVault {
    private const val AVATAR_DIR_NAME = "avatars"
    private val supportedExtensions = setOf("jpg", "jpeg", "png", "webp")

    private val defaultMetadata = mapOf(
        "luna" to ("Luna Classic" to "Editorial Twilight"),
        "aira" to ("Aira Classic" to "Modern Studio"),
        "sora" to ("Sora Classic" to "Astral Fantasy"),
        "nadia" to ("Nadia Classic" to "Neon Casual"),
        "betty" to ("Betty" to "Warm Portrait"),
        "jean" to ("Jean" to "Sharp Professional"),
        "doctor" to ("Keira Portrait" to "Evening Glow"),
        "shirley" to ("Shirley" to "Soft Aesthetic"),
        "elena" to ("Elena" to "Bright Casual"),
        "yuki" to ("Yuki" to "Sweet Minimal"),
        "claire" to ("Claire" to "Bold Portrait"),
        "sophia" to ("Sophia" to "Cozy Soft"),
        "mia" to ("Mia" to "Sunlit Garden"),
        "rachel" to ("Rachel" to "Evening Lounge")
    )

    fun defaultAvatarItems(): List<DefaultGalleryPhoto> =
        PersonaAssets.avatarKeys.map { key ->
            val (label, style) = defaultMetadata[key]
                ?: (key.replaceFirstChar { it.uppercase() } to "Default Portrait")
            DefaultGalleryPhoto(
                key = key,
                label = label,
                drawableResId = PersonaAssets.drawableForKey(key),
                styleTag = style
            )
        }

    fun avatarDirectory(context: Context): File =
        File(context.filesDir, AVATAR_DIR_NAME).apply { mkdirs() }

    suspend fun listCustomPhotos(context: Context): List<CustomGalleryPhoto> =
        withContext(Dispatchers.IO) {
            val dir = avatarDirectory(context)
            val files = dir.listFiles().orEmpty()
            files
                .filter { file ->
                    file.isFile &&
                        file.length() > 0L &&
                        file.extension.lowercase() in supportedExtensions
                }
                .sortedByDescending { it.lastModified() }
                .map { file ->
                    CustomGalleryPhoto(
                        filePath = file.absolutePath,
                        fileName = file.name,
                        sizeBytes = file.length(),
                        lastModifiedMs = file.lastModified()
                    )
                }
        }

    suspend fun importPhotoFromUri(context: Context, uri: Uri): Result<CustomGalleryPhoto> =
        withContext(Dispatchers.IO) {
            try {
                val dir = avatarDirectory(context)
                val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
                val ext = when {
                    mime.contains("png") -> "png"
                    mime.contains("webp") -> "webp"
                    else -> "jpg"
                }
                val file = File(dir, "avatar_${System.currentTimeMillis()}.$ext")
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("Gagal membaca file foto."))
                input.use { src ->
                    FileOutputStream(file).use { dst ->
                        src.copyTo(dst)
                    }
                }
                if (file.length() <= 0L) {
                    file.delete()
                    return@withContext Result.failure(IllegalStateException("File foto kosong atau rusak."))
                }
                Result.success(
                    CustomGalleryPhoto(
                        filePath = file.absolutePath,
                        fileName = file.name,
                        sizeBytes = file.length(),
                        lastModifiedMs = file.lastModified()
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun deleteCustomPhoto(context: Context, filePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val dirCanonical = avatarDirectory(context).canonicalPath
                val target = File(filePath)
                val targetCanonical = target.canonicalPath
                if (!targetCanonical.startsWith(dirCanonical + File.separator)) {
                    return@withContext Result.failure(SecurityException("Path foto berada di luar penyimpanan galeri."))
                }
                if (target.exists() && !target.delete()) {
                    return@withContext Result.failure(IllegalStateException("Tidak dapat menghapus file foto."))
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun formatFileSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
