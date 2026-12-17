package com.example.data.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.R
import com.example.data.local.AuthAccountPrefs
import com.example.data.local.DisplayPreferencesDataStore
import com.example.data.local.DisplaySettings
import com.example.data.local.MediaDao
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.data.local.hashPassword
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

class SignageRepository(
    private val context: Context,
    private val mediaDao: MediaDao,
    private val preferences: DisplayPreferencesDataStore,
) {
    private val reorderMutex = Mutex()

    val allMedia: Flow<List<MediaItemEntity>> = mediaDao.observeAllMedia()
    val activeMedia: Flow<List<MediaItemEntity>> = mediaDao.observeActiveMedia()
    val displaySettings: Flow<DisplaySettings> = preferences.settingsFlow
    val authAccount: Flow<AuthAccountPrefs> = preferences.authAccountFlow

    suspend fun getAuthAccountSnapshot(): AuthAccountPrefs = withContext(Dispatchers.IO) {
        preferences.authAccountFlow.first()
    }

    suspend fun authenticate(
        email: String,
        password: String,
        rememberMe: Boolean,
    ): Result<AuthAccountPrefs> = withContext(Dispatchers.IO) {
        val current = preferences.authAccountFlow.first()
        val normalizedEmail = email.trim().lowercase()
        val expectedEmail = current.adminEmail.trim().lowercase()
        val inputHash = hashPassword(password)
        val isMockMatch = normalizedEmail == "admin@layartv.id" && inputHash == hashPassword("admin123")
        val isSavedAccountMatch = normalizedEmail == expectedEmail && inputHash == current.passwordHash
        if (isMockMatch || isSavedAccountMatch) {
            preferences.saveLoginSession(rememberMe = rememberMe, persistLoggedIn = rememberMe)
            Result.success(current.copy(rememberMe = rememberMe, isLoggedIn = rememberMe))
        } else {
            Result.failure(IllegalArgumentException("Email atau kata sandi tidak sesuai."))
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        preferences.clearLoginSession()
    }

    suspend fun ensureInitialSamples() = withContext(Dispatchers.IO) {
        val currentSettings = preferences.settingsFlow.first()
        if (!currentSettings.hasSeededSamples && mediaDao.getMediaCount() == 0) {
            val pkg = context.packageName
            val samples = listOf(
                MediaItemEntity(
                    title = "Layar Studio Ambient",
                    fileUri = "android.resource://$pkg/${R.drawable.img_signage_studio_1797443728168}",
                    mediaType = MediaType.IMAGE,
                    sortOrder = 1,
                    isActive = true,
                    fileSizeBytes = 0L,
                    isBundledSample = true,
                ),
                MediaItemEntity(
                    title = "Promo Lounge & Kafe",
                    fileUri = "android.resource://$pkg/${R.drawable.img_signage_lounge_1797443728177}",
                    mediaType = MediaType.IMAGE,
                    sortOrder = 2,
                    isActive = true,
                    fileSizeBytes = 0L,
                    isBundledSample = true,
                ),
            )
            mediaDao.insertAll(samples)
            preferences.markSeeded()
        }
    }

    suspend fun importMediaFromUri(
        uri: Uri,
        customTitle: String? = null,
        onProgress: (Float) -> Unit = {},
    ): Result<MediaItemEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri).orEmpty()
            val rawName = queryDisplayName(resolver, uri)
            val extLower = rawName.substringAfterLast('.', missingDelimiterValue = "")
                .lowercase(Locale.ROOT)
            val isVideoExt = extLower in setOf("mp4", "webm", "mkv", "mov", "3gp", "m4v")
            val mediaType = if (mimeType.startsWith("video/") || (mimeType.isBlank() && isVideoExt)) {
                MediaType.VIDEO
            } else {
                MediaType.IMAGE
            }
            val cleanTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() }
                ?: rawName.substringBeforeLast('.').ifBlank {
                    if (mediaType == MediaType.VIDEO) "Video Signage" else "Gambar Signage"
                }

            val ext = extLower.takeIf { it.isNotBlank() }
                ?: if (mediaType == MediaType.VIDEO) "mp4" else "jpg"

            val mediaDir = File(context.filesDir, "signage_media").apply { mkdirs() }
            val destFile = File(mediaDir, "${UUID.randomUUID()}.$ext")

            val totalBytes = queryFileSize(resolver, uri)
            var copiedBytes = 0L
            var lastReportedProgress = 0f

            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copiedBytes += read
                        if (totalBytes > 0) {
                            val currentProgress = (copiedBytes.toFloat() / totalBytes).coerceIn(0.05f, 0.95f)
                            if (currentProgress - lastReportedProgress >= 0.02f) {
                                lastReportedProgress = currentProgress
                                onProgress(currentProgress)
                            }
                        }
                    }
                    output.flush()
                }
            } ?: error("Tidak dapat membaca file yang dipilih.")

            onProgress(1f)

            val nextOrder = (mediaDao.getMaxSortOrder() ?: 0) + 1
            val entity = MediaItemEntity(
                title = cleanTitle,
                fileUri = Uri.fromFile(destFile).toString(),
                mediaType = mediaType,
                sortOrder = nextOrder,
                isActive = true,
                fileSizeBytes = destFile.length(),
                isBundledSample = false,
            )
            val insertedId = mediaDao.insert(entity)
            entity.copy(id = insertedId)
        }
    }

    suspend fun toggleActive(item: MediaItemEntity) = withContext(Dispatchers.IO) {
        mediaDao.update(item.copy(isActive = !item.isActive))
    }

    suspend fun updateTitle(item: MediaItemEntity, newTitle: String) = withContext(Dispatchers.IO) {
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) {
            mediaDao.update(item.copy(title = trimmed))
        }
    }

    suspend fun moveItemByDelta(itemId: Long, delta: Int) =
        withContext(Dispatchers.IO) {
            reorderMutex.withLock {
                val items = mediaDao.getAllMediaSnapshot()
                val fromIndex = items.indexOfFirst { it.id == itemId }
                val toIndex = fromIndex + delta
                if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) {
                    return@withContext
                }
                val mutable = items.toMutableList()
                val moved = mutable.removeAt(fromIndex)
                mutable.add(toIndex, moved)
                val reindexed = mutable.mapIndexed { index, media ->
                    media.copy(sortOrder = index + 1)
                }
                mediaDao.updateAll(reindexed)
            }
        }

    suspend fun deleteMedia(item: MediaItemEntity) = withContext(Dispatchers.IO) {
        mediaDao.delete(item)
        if (!item.isBundledSample && item.fileUri.startsWith("file://")) {
            val path = Uri.parse(item.fileUri).path
            if (!path.isNullOrBlank()) {
                runCatching { File(path).delete() }
            }
        }
    }

    suspend fun importLogoFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val rawName = queryDisplayName(resolver, uri)
            val ext = rawName.substringAfterLast('.', "png").ifBlank { "png" }
            val brandingDir = File(context.filesDir, "signage_branding").apply { mkdirs() }
            val oldPath = preferences.settingsFlow.first().logoPath
            val destFile = File(brandingDir, "logo_${UUID.randomUUID()}.$ext")

            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: error("Tidak dapat membaca gambar logo.")

            val fileUri = Uri.fromFile(destFile).toString()
            preferences.updateLogoPath(fileUri)

            if (!oldPath.isNullOrBlank() && oldPath.startsWith("file://")) {
                Uri.parse(oldPath).path?.let { runCatching { File(it).delete() } }
            }
            fileUri
        }
    }

    suspend fun removeLogo() = withContext(Dispatchers.IO) {
        val oldPath = preferences.settingsFlow.first().logoPath
        preferences.updateLogoPath(null)
        if (!oldPath.isNullOrBlank() && oldPath.startsWith("file://")) {
            Uri.parse(oldPath).path?.let { runCatching { File(it).delete() } }
        }
    }

    suspend fun updateDisplayControls(
        showClock: Boolean,
        enableKenBurns: Boolean,
        imageDurationSeconds: Int,
    ) = withContext(Dispatchers.IO) {
        preferences.updateDisplayControls(
            showClock = showClock,
            enableKenBurns = enableKenBurns,
            imageDurationSeconds = imageDurationSeconds,
        )
    }

    suspend fun saveSettings(
        showClock: Boolean,
        enableKenBurns: Boolean,
        imageDurationSeconds: Int,
        screenName: String,
        adminName: String,
        adminEmail: String,
    ) = withContext(Dispatchers.IO) {
        preferences.updateSettings(
            showClock = showClock,
            enableKenBurns = enableKenBurns,
            imageDurationSeconds = imageDurationSeconds,
            screenName = screenName,
            adminName = adminName,
            adminEmail = adminEmail,
        )
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx) ?: "media"
            }
        }
        return uri.lastPathSegment ?: "media"
    }

    private fun queryFileSize(resolver: ContentResolver, uri: Uri): Long {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0) return cursor.getLong(idx)
            }
        }
        return 0L
    }
}
