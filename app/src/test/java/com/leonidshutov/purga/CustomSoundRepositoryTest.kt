package com.leonidshutov.purga

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CustomSoundRepositoryTest {

    private lateinit var app: Application
    private lateinit var repo: CustomSoundRepository
    private lateinit var provider: FakeDocsProvider
    private lateinit var stagingDir: File

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE).edit { clear() }
        File(app.filesDir, "custom_sounds").deleteRecursively()
        stagingDir = File(app.cacheDir, "fake_docs").apply {
            deleteRecursively()
            mkdirs()
        }
        provider = FakeDocsProvider(stagingDir).apply {
            attachInfo(app, ProviderInfo().apply { authority = AUTHORITY })
        }
        ShadowContentResolver.registerProviderInternal(AUTHORITY, provider)
        repo = CustomSoundRepository(app)
    }

    @After
    fun tearDown() {
        File(app.filesDir, "custom_sounds").deleteRecursively()
        stagingDir.deleteRecursively()
    }

    @Test
    fun importRenameDelete_fullLifecycleWorks() {
        val uri = stageDocument(
            path = "my_rain_track.ogg",
            displayName = "my_rain_track.ogg",
            mimeType = "audio/ogg",
            bytes = byteArrayOf(0x4F, 0x67, 0x67, 0x53, 1, 2, 3)
        )

        val imported = repo.importFromUri(uri)
        assertTrue(imported.isSuccess)
        val entry = imported.getOrThrow()
        assertEquals("my rain track", entry.displayName)
        assertTrue(entry.storedFileName.endsWith(".ogg"))
        assertTrue(repo.getFile(entry).exists())
        assertEquals(1, repo.getAll().size)

        assertTrue(repo.rename(entry.id, "  Cabin Rain  "))
        assertEquals("Cabin Rain", repo.getAll().first().displayName)
        assertFalse(repo.rename(entry.id, "   "))
        assertFalse(repo.rename("nonexistent", "Nope"))

        assertTrue(repo.delete(entry.id))
        assertFalse(repo.getFile(entry).exists())
        assertTrue(repo.getAll().isEmpty())
        assertFalse(repo.delete(entry.id))
    }

    @Test
    fun importFromUri_rejectsUnsupportedMimeAndEmptyFile() {
        val imageUri = stageDocument(
            path = "photo.png",
            displayName = "photo.png",
            mimeType = "image/png",
            bytes = byteArrayOf(1, 2, 3)
        )
        assertTrue(repo.importFromUri(imageUri).isFailure)
        assertTrue(repo.getAll().isEmpty())

        val emptyUri = stageDocument(
            path = "empty.mp3",
            displayName = "empty.mp3",
            mimeType = "audio/mpeg",
            bytes = byteArrayOf()
        )
        assertTrue(repo.importFromUri(emptyUri).isFailure)
        assertTrue(repo.getAll().isEmpty())
        val customDir = File(app.filesDir, "custom_sounds")
        assertTrue(customDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun getAll_skipsEntriesWhoseBackingFileWasDeletedExternally() {
        val uri = stageDocument(
            path = "ghost.wav",
            displayName = "ghost.wav",
            mimeType = "audio/wav",
            bytes = byteArrayOf(1, 2, 3, 4)
        )
        val entry = repo.importFromUri(uri).getOrThrow()
        assertTrue(repo.getFile(entry).delete())
        assertTrue(repo.getAll().isEmpty())
    }

    private fun stageDocument(
        path: String,
        displayName: String,
        mimeType: String,
        bytes: ByteArray
    ): Uri {
        val uri = Uri.parse("content://$AUTHORITY/$path")
        provider.put(uri, displayName, mimeType, bytes)
        return uri
    }

    private class FakeDocsProvider(private val dir: File) : ContentProvider() {
        private data class Doc(val name: String, val mime: String, val file: File)
        private val docs = mutableMapOf<Uri, Doc>()

        fun put(uri: Uri, name: String, mime: String, bytes: ByteArray) {
            val f = File(dir, name).apply { writeBytes(bytes) }
            docs[uri] = Doc(name, mime, f)
        }

        override fun onCreate(): Boolean = true
        override fun getType(uri: Uri): String? = docs[uri]?.mime
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? {
            val doc = docs[uri] ?: return null
            return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply {
                addRow(arrayOf(doc.name))
            }
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
            val doc = docs[uri] ?: return null
            return ParcelFileDescriptor.open(doc.file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    companion object {
        private const val AUTHORITY = "com.example.docs"
    }
}
