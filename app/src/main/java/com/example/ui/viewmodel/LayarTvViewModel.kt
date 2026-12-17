package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DisplaySettings
import com.example.data.local.MediaItemEntity
import com.example.data.repository.SignageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MediaFilter {
    ALL,
    ACTIVE,
    INACTIVE,
}

data class LayarTvUiState(
    val allMedia: List<MediaItemEntity> = emptyList(),
    val activeMedia: List<MediaItemEntity> = emptyList(),
    val filteredMedia: List<MediaItemEntity> = emptyList(),
    val isMediaLoaded: Boolean = false,
    val filter: MediaFilter = MediaFilter.ALL,
    val settings: DisplaySettings = DisplaySettings(),
    val isAuthResolved: Boolean = false,
    val isAuthenticated: Boolean = false,
    val isAuthBusy: Boolean = false,
    val authError: String? = null,
    val isImporting: Boolean = false,
    val importProgress: Float = 0f,
    val mediaError: String? = null,
    val logoError: String? = null,
    val isPreviewMuted: Boolean = true,
    val previewModalItem: MediaItemEntity? = null,
    val pendingDeleteItem: MediaItemEntity? = null,
    val pendingEditTitleItem: MediaItemEntity? = null,
    val snackbarMessage: String? = null,
    val settingsSavedTimestamp: Long = 0L,
)

private data class TransientUiState(
    val isMediaLoaded: Boolean = false,
    val filter: MediaFilter = MediaFilter.ALL,
    val isAuthResolved: Boolean = false,
    val isAuthenticated: Boolean = false,
    val isAuthBusy: Boolean = false,
    val authError: String? = null,
    val isImporting: Boolean = false,
    val importProgress: Float = 0f,
    val mediaError: String? = null,
    val logoError: String? = null,
    val isPreviewMuted: Boolean = true,
    val previewModalItem: MediaItemEntity? = null,
    val pendingDeleteItem: MediaItemEntity? = null,
    val pendingEditTitleItem: MediaItemEntity? = null,
    val snackbarMessage: String? = null,
    val settingsSavedTimestamp: Long = 0L,
)

class LayarTvViewModel(
    private val repository: SignageRepository,
) : ViewModel() {

    private val transientState = MutableStateFlow(TransientUiState())

    val uiState: StateFlow<LayarTvUiState> = combine(
        repository.allMedia.onEach {
            transientState.update { state ->
                if (state.isMediaLoaded) state else state.copy(isMediaLoaded = true)
            }
        },
        repository.activeMedia,
        repository.displaySettings,
        transientState,
    ) { all, active, settings, ui ->
        val filtered = when (ui.filter) {
            MediaFilter.ALL -> all
            MediaFilter.ACTIVE -> all.filter { it.isActive }
            MediaFilter.INACTIVE -> all.filter { !it.isActive }
        }
        LayarTvUiState(
            allMedia = all,
            activeMedia = active,
            filteredMedia = filtered,
            isMediaLoaded = ui.isMediaLoaded,
            filter = ui.filter,
            settings = settings,
            isAuthResolved = ui.isAuthResolved,
            isAuthenticated = ui.isAuthenticated,
            isAuthBusy = ui.isAuthBusy,
            authError = ui.authError,
            isImporting = ui.isImporting,
            importProgress = ui.importProgress,
            mediaError = ui.mediaError,
            logoError = ui.logoError,
            isPreviewMuted = ui.isPreviewMuted,
            previewModalItem = ui.previewModalItem,
            pendingDeleteItem = ui.pendingDeleteItem,
            pendingEditTitleItem = ui.pendingEditTitleItem,
            snackbarMessage = ui.snackbarMessage,
            settingsSavedTimestamp = ui.settingsSavedTimestamp,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LayarTvUiState(),
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialSamples()
            val account = repository.getAuthAccountSnapshot()
            transientState.update {
                it.copy(
                    isAuthResolved = true,
                    isAuthenticated = account.isLoggedIn && account.rememberMe,
                )
            }
        }
    }

    fun clearAuthError() {
        transientState.update { it.copy(authError = null) }
    }

    fun clearMediaError() {
        transientState.update { it.copy(mediaError = null) }
    }

    fun clearLogoError() {
        transientState.update { it.copy(logoError = null) }
    }

    fun login(email: String, password: String, rememberMe: Boolean) {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@")) {
            transientState.update { it.copy(authError = "Masukkan alamat email yang valid.") }
            return
        }
        if (password.isEmpty()) {
            transientState.update { it.copy(authError = "Kata sandi tidak boleh kosong.") }
            return
        }
        viewModelScope.launch {
            transientState.update { it.copy(isAuthBusy = true, authError = null) }
            val result = repository.authenticate(trimmedEmail, password, rememberMe)
            result.onSuccess { account ->
                transientState.update {
                    it.copy(
                        isAuthBusy = false,
                        isAuthenticated = true,
                        authError = null,
                        snackbarMessage = "Selamat datang, ${account.adminName}",
                    )
                }
            }.onFailure { err ->
                transientState.update {
                    it.copy(
                        isAuthBusy = false,
                        authError = err.message ?: "Email atau kata sandi tidak sesuai.",
                    )
                }
            }
        }
    }

    fun logout() {
        transientState.update {
            it.copy(
                isAuthenticated = false,
                authError = null,
                snackbarMessage = "Anda telah keluar dari akun",
            )
        }
        viewModelScope.launch {
            repository.logout()
        }
    }

    fun setFilter(filter: MediaFilter) {
        transientState.update { it.copy(filter = filter) }
    }

    fun togglePreviewMute() {
        transientState.update { it.copy(isPreviewMuted = !it.isPreviewMuted) }
    }

    fun importMedia(uri: Uri, customTitle: String? = null) {
        viewModelScope.launch {
            transientState.update {
                it.copy(
                    isImporting = true,
                    importProgress = 0.08f,
                    mediaError = null,
                )
            }
            val result = repository.importMediaFromUri(
                uri = uri,
                customTitle = customTitle,
                onProgress = { progress ->
                    transientState.update { it.copy(importProgress = progress) }
                },
            )
            result.onSuccess { added ->
                transientState.update {
                    it.copy(
                        isImporting = false,
                        importProgress = 0f,
                        mediaError = null,
                        snackbarMessage = "\"${added.title}\" berhasil ditambahkan ke playlist",
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal mengunggah media. Periksa file lalu coba pilih ulang."
                transientState.update {
                    it.copy(
                        isImporting = false,
                        importProgress = 0f,
                        mediaError = msg,
                        snackbarMessage = msg,
                    )
                }
            }
        }
    }

    fun toggleMediaActive(item: MediaItemEntity) {
        viewModelScope.launch {
            repository.toggleActive(item)
            val statusText = if (!item.isActive) "diaktifkan" else "dinonaktifkan"
            transientState.update {
                it.copy(snackbarMessage = "\"${item.title}\" $statusText")
            }
        }
    }

    fun moveMediaUp(item: MediaItemEntity) {
        viewModelScope.launch {
            repository.moveItemByDelta(item.id, -1)
        }
    }

    fun moveMediaDown(item: MediaItemEntity) {
        viewModelScope.launch {
            repository.moveItemByDelta(item.id, 1)
        }
    }

    fun openPreviewModal(item: MediaItemEntity) {
        transientState.update { it.copy(previewModalItem = item) }
    }

    fun closePreviewModal() {
        transientState.update { it.copy(previewModalItem = null) }
    }

    fun requestDeleteMedia(item: MediaItemEntity) {
        transientState.update { it.copy(pendingDeleteItem = item) }
    }

    fun cancelDeleteMedia() {
        transientState.update { it.copy(pendingDeleteItem = null) }
    }

    fun confirmDeleteMedia() {
        val target = transientState.value.pendingDeleteItem ?: return
        viewModelScope.launch {
            repository.deleteMedia(target)
            transientState.update {
                it.copy(
                    pendingDeleteItem = null,
                    snackbarMessage = "\"${target.title}\" dihapus dari playlist",
                )
            }
        }
    }

    fun requestEditTitle(item: MediaItemEntity) {
        transientState.update { it.copy(pendingEditTitleItem = item) }
    }

    fun cancelEditTitle() {
        transientState.update { it.copy(pendingEditTitleItem = null) }
    }

    fun confirmEditTitle(newTitle: String) {
        val target = transientState.value.pendingEditTitleItem ?: return
        viewModelScope.launch {
            repository.updateTitle(target, newTitle)
            transientState.update {
                it.copy(
                    pendingEditTitleItem = null,
                    snackbarMessage = "Judul media diperbarui",
                )
            }
        }
    }

    fun importLogo(uri: Uri) {
        viewModelScope.launch {
            transientState.update { it.copy(logoError = null) }
            val result = repository.importLogoFromUri(uri)
            result.onSuccess {
                transientState.update {
                    it.copy(
                        logoError = null,
                        snackbarMessage = "Logo branding diperbarui",
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal memuat gambar logo. Pilih file PNG, JPG, atau WEBP lain."
                transientState.update {
                    it.copy(
                        logoError = msg,
                        snackbarMessage = msg,
                    )
                }
            }
        }
    }

    fun removeLogo() {
        viewModelScope.launch {
            repository.removeLogo()
            transientState.update {
                it.copy(
                    logoError = null,
                    snackbarMessage = "Logo branding dihapus",
                )
            }
        }
    }

    fun updateDisplayControls(
        showClock: Boolean,
        enableKenBurns: Boolean,
        imageDurationSeconds: Int,
    ) {
        viewModelScope.launch {
            repository.updateDisplayControls(
                showClock = showClock,
                enableKenBurns = enableKenBurns,
                imageDurationSeconds = imageDurationSeconds,
            )
            transientState.update {
                it.copy(settingsSavedTimestamp = System.currentTimeMillis())
            }
        }
    }

    fun saveDisplaySettings(
        showClock: Boolean,
        enableKenBurns: Boolean,
        imageDurationSeconds: Int,
        screenName: String,
        adminName: String,
        adminEmail: String,
    ) {
        val trimmedEmail = adminEmail.trim()
        if (trimmedEmail.isNotEmpty() && !trimmedEmail.contains("@")) {
            transientState.update {
                it.copy(snackbarMessage = "Format email admin tidak valid.")
            }
            return
        }
        viewModelScope.launch {
            repository.saveSettings(
                showClock = showClock,
                enableKenBurns = enableKenBurns,
                imageDurationSeconds = imageDurationSeconds,
                screenName = screenName,
                adminName = adminName,
                adminEmail = trimmedEmail,
            )
            transientState.update {
                it.copy(
                    settingsSavedTimestamp = System.currentTimeMillis(),
                    snackbarMessage = "Pengaturan layar tersimpan",
                )
            }
        }
    }

    fun clearSnackbar() {
        transientState.update { it.copy(snackbarMessage = null) }
    }
}

class LayarTvViewModelFactory(
    private val repository: SignageRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LayarTvViewModel::class.java)) {
            return LayarTvViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
