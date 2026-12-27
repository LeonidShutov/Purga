package com.leonidshutov.purga

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID

data class CustomSoundEntry(
    val id: String,
    val displayName: String,
    val storedFileName: String
)

internal object CustomSoundCodec {
    fun encode(entries: List<CustomSoundEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("displayName", entry.displayName)
                    .put("storedFileName", entry.storedFileName)
            )
        }
        return array.toString()
    }

    fun isSafeFileName(fileName: String): Boolean {
        return fileName.isNotBlank() &&
            !fileName.contains('/') &&
            !fileName.contains('\\') &&
            !fileName.contains("..")
    }

    fun isSupportedAudio(rawName: String?, mimeType: String?): Boolean {
        val normalizedMime = mimeType?.lowercase()?.trim()
        if (normalizedMime != null) {
            if (normalizedMime.startsWith("audio/") || normalizedMime == "application/ogg") {
                return true
            }
            if (normalizedMime != "application/octet-stream") {
                return false
            }
        }
        val ext = rawName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return ext in SUPPORTED_EXTENSIONS
    }

    fun decode(json: String?): List<CustomSoundEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val displayName = obj.optString("displayName")
                    val storedFileName = obj.optString("storedFileName")
                    if (id.isNotBlank() && displayName.isNotBlank() && isSafeFileName(storedFileName)) {
                        add(CustomSoundEntry(id, displayName, storedFileName))
                    }
                }
            }
        }.getOrElse { emptyList() }
    }

    fun sanitizeDisplayName(rawName: String?): String {
        val cleaned = rawName
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.trim()
            .orEmpty()
        return if (cleaned.isNotBlank()) cleaned.take(60) else "Custom Sound"
    }

    fun resolveExtension(rawName: String?, mimeType: String?): String {
        val fromName = rawName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        if (fromName in SUPPORTED_EXTENSIONS) {
            return fromName
        }
        return when (mimeType?.lowercase()) {
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/mp4", "audio/x-m4a", "audio/aac" -> "m4a"
            "audio/ogg", "application/ogg" -> "ogg"
            "audio/opus" -> "opus"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/flac" -> "flac"
            else -> "mp3"
        }
    }

    val SUPPORTED_EXTENSIONS = setOf("mp3", "m4a", "ogg", "opus", "wav", "aac", "flac")
    const val MAX_FILE_BYTES = 100L * 1024L * 1024L // 100 MB
}

class CustomSoundRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val storageDir: File = File(appContext.filesDir, DIR_NAME).apply { mkdirs() }

    fun getAll(): List<CustomSoundEntry> {
        val decoded = CustomSoundCodec.decode(prefs.getString(KEY_CUSTOM_SOUNDS, null))
        return decoded.filter { File(storageDir, it.storedFileName).exists() }
    }

    fun getFile(entry: CustomSoundEntry): File = File(storageDir, entry.storedFileName)

    fun importFromUri(uri: Uri): Result<CustomSoundEntry> = runCatching {
        val rawName = queryDisplayName(uri)
        val mimeType = appContext.contentResolver.getType(uri)
        if (!CustomSoundCodec.isSupportedAudio(rawName, mimeType)) {
            error("Unsupported file type: $mimeType ($rawName)")
        }
        val ext = CustomSoundCodec.resolveExtension(rawName, mimeType)
        val id = "custom_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val storedFileName = "$id.$ext"
        val targetFile = File(storageDir, storedFileName)

        try {
            val input = appContext.contentResolver.openInputStream(uri)
                ?: error("Unable to open selected audio file")
            var totalBytes = 0L
            input.use { src ->
                targetFile.outputStream().use { dst ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > CustomSoundCodec.MAX_FILE_BYTES) {
                            error("Audio file exceeds ${CustomSoundCodec.MAX_FILE_BYTES / (1024 * 1024)} MB limit")
                        }
                        dst.write(buffer, 0, read)
                    }
                }
            }
            if (totalBytes <= 0L) {
                error("Selected audio file is empty")
            }
        } catch (e: Exception) {
            targetFile.delete()
            throw e
        }

        val entry = CustomSoundEntry(
            id = id,
            displayName = CustomSoundCodec.sanitizeDisplayName(rawName),
            storedFileName = storedFileName
        )
        val updated = getAll() + entry
        save(updated)
        entry
    }.onFailure { e ->
        Timber.e(e, "Failed to import custom sound from uri=$uri")
    }

    fun rename(id: String, newDisplayName: String): Boolean {
        val trimmed = newDisplayName.trim().take(60)
        if (trimmed.isBlank()) return false
        val current = getAll()
        var found = false
        val updated = current.map { entry ->
            if (entry.id == id) {
                found = true
                entry.copy(displayName = trimmed)
            } else {
                entry
            }
        }
        if (found) {
            save(updated)
        }
        return found
    }

    fun delete(id: String): Boolean {
        val current = getAll()
        val target = current.firstOrNull { it.id == id } ?: return false
        runCatching { getFile(target).delete() }
            .onFailure { e -> Timber.w(e, "Failed to delete custom sound file ${target.storedFileName}") }
        save(current.filterNot { it.id == id })
        return true
    }

    private fun save(entries: List<CustomSoundEntry>) {
        prefs.edit { putString(KEY_CUSTOM_SOUNDS, CustomSoundCodec.encode(entries)) }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) cursor.getString(index) else null
                    } else {
                        null
                    }
                }
        }.getOrNull() ?: uri.lastPathSegment
    }

    companion object {
        private const val PREFS_NAME = "sound_prefs"
        private const val KEY_CUSTOM_SOUNDS = "custom_sounds_json"
        private const val DIR_NAME = "custom_sounds"
    }
}
