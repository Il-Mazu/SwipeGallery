package com.ilmazu.swipegallery.ui

import android.app.Application
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ilmazu.swipegallery.BuildConfig
import com.ilmazu.swipegallery.data.GalleryRepository
import com.ilmazu.swipegallery.data.SessionStore
import com.ilmazu.swipegallery.model.PhotoItem
import com.ilmazu.swipegallery.model.formatFileSize
import com.ilmazu.swipegallery.state.DeckState
import com.ilmazu.swipegallery.state.SwipeAction
import com.ilmazu.swipegallery.update.AppUpdater
import com.ilmazu.swipegallery.update.InstallResult
import com.ilmazu.swipegallery.update.ReleaseInfo
import com.ilmazu.swipegallery.update.UpdateCheckResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class SwipeUiState(
    val deck: DeckState = DeckState(),
    val isLoading: Boolean = false,
    val hasPermission: Boolean = false,
    val isPartialAccess: Boolean = false,
    val missingVideoPermission: Boolean = false,
    val showTrashScreen: Boolean = false,
    val fullscreenPhoto: PhotoItem? = null,
    val snackbarMessage: String? = null,
    val availableUpdate: ReleaseInfo? = null,
    val isCheckingUpdate: Boolean = false,
    val updateDownloadProgress: Float? = null,
    val downloadedApkPath: String? = null,
    val needsInstallPermission: Boolean = false,
)

class SwipeViewModel(application: Application) : AndroidViewModel(application) {
    private val sessionStore = SessionStore(application)
    private val _uiState = MutableStateFlow(SwipeUiState())
    val uiState: StateFlow<SwipeUiState> = _uiState.asStateFlow()

    private var pendingTrashBatchIds: Set<Long> = emptySet()

    init {
        checkForUpdates(manual = false)
    }

    fun onPermissionState(granted: Boolean, partial: Boolean, missingVideoAccess: Boolean) {
        val current = _uiState.value
        val videoJustGranted = current.missingVideoPermission && !missingVideoAccess
        val shouldLoad = granted && (current.deck.allPhotos.isEmpty() || !current.hasPermission || videoJustGranted)
        _uiState.update {
            it.copy(
                hasPermission = granted,
                isPartialAccess = partial,
                missingVideoPermission = missingVideoAccess,
            )
        }
        if (shouldLoad) {
            reloadGallery()
        }
    }

    fun reloadGallery() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val photos = GalleryRepository.loadPhotos(getApplication())
            val savedKept = sessionStore.loadKeptIds()
            val savedTrashed = sessionStore.loadTrashedIds()
            val savedBucket = sessionStore.loadSelectedBucket()
            val savedAnchor = sessionStore.loadAnchorPhotoId()
            val savedHistory = sessionStore.loadHistory()
            _uiState.update { state ->
                val nextDeck = state.deck.withLoadedPhotos(
                    photos = photos,
                    savedKept = savedKept,
                    savedTrashed = savedTrashed,
                    savedBucket = savedBucket,
                    savedAnchorPhotoId = savedAnchor,
                    savedHistory = savedHistory,
                )
                sessionStore.save(nextDeck)
                state.copy(deck = nextDeck, isLoading = false)
            }
        }
    }

    fun swipe(action: SwipeAction) {
        updateDeck { it.swipeCurrent(action) }
    }

    fun undo() {
        updateDeck { it.undo() }
    }

    fun selectBucket(bucket: String?) {
        updateDeck { it.selectBucket(bucket) }
    }

    fun openTrash(open: Boolean) {
        _uiState.update { it.copy(showTrashScreen = open) }
    }

    fun restoreFromTrash(photoId: Long) {
        updateDeck { it.restoreFromTrash(photoId) }
    }

    fun restoreAllFromTrash() {
        updateDeck { it.restoreAllFromTrash() }
    }

    fun resetKept() {
        updateDeck { it.resetKept() }
        _uiState.update { it.copy(snackbarMessage = "Sessione azzerata: tutte le foto sono di nuovo nel mazzo") }
    }

    fun setFullscreenPhoto(photo: PhotoItem?) {
        _uiState.update { it.copy(fullscreenPhoto = photo) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun buildTrashIntentSender(): IntentSender? {
        val trashedItems = _uiState.value.deck.trashedPhotos
        if (trashedItems.isEmpty()) return null
        pendingTrashBatchIds = trashedItems.map { it.id }.toSet()
        return GalleryRepository.createTrashIntentSender(getApplication(), trashedItems)
    }

    fun onTrashBatchResult(confirmed: Boolean) {
        val batchIds = pendingTrashBatchIds
        pendingTrashBatchIds = emptySet()
        if (!confirmed || batchIds.isEmpty()) return

        val currentDeck = _uiState.value.deck
        val freedBytes = currentDeck.allPhotos
            .asSequence()
            .filter { it.id in batchIds }
            .sumOf { it.sizeBytes }
        val nextDeck = currentDeck.commitTrashSuccess(batchIds)
        sessionStore.save(nextDeck)
        val countLabel = if (batchIds.size == 1) "1 elemento spostato" else "${batchIds.size} elementi spostati"
        _uiState.update {
            it.copy(
                deck = nextDeck,
                showTrashScreen = false,
                snackbarMessage = "$countLabel nel cestino (${formatFileSize(freedBytes)})",
            )
        }
    }

    fun checkForUpdates(manual: Boolean) {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true) }
            when (val result = AppUpdater.checkLatestRelease(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.Available -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = result.release,
                        )
                    }
                }
                UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            snackbarMessage = if (manual) {
                                "Sei già all'ultima versione (v${BuildConfig.VERSION_NAME})"
                            } else {
                                it.snackbarMessage
                            },
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            snackbarMessage = if (manual) {
                                "Controllo aggiornamenti non riuscito: ${result.message}"
                            } else {
                                it.snackbarMessage
                            },
                        )
                    }
                }
            }
        }
    }

    fun startUpdateDownload() {
        val release = _uiState.value.availableUpdate ?: return
        if (_uiState.value.updateDownloadProgress != null) return

        val existingPath = _uiState.value.downloadedApkPath
        if (existingPath != null && File(existingPath).exists()) {
            retryInstallDownloadedApk()
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(updateDownloadProgress = 0f) }
            try {
                val apkFile = AppUpdater.downloadApk(
                    context = getApplication(),
                    downloadUrl = release.apkDownloadUrl,
                    onProgress = { progress ->
                        _uiState.update { it.copy(updateDownloadProgress = progress) }
                    },
                )
                _uiState.update {
                    it.copy(
                        updateDownloadProgress = null,
                        downloadedApkPath = apkFile.absolutePath,
                    )
                }
                triggerApkInstall(apkFile)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        updateDownloadProgress = null,
                        snackbarMessage = "Download aggiornamento fallito: ${e.message ?: "errore"}",
                    )
                }
            }
        }
    }

    fun retryInstallDownloadedApk() {
        val path = _uiState.value.downloadedApkPath ?: return
        val file = File(path)
        if (!file.exists()) {
            _uiState.update { it.copy(downloadedApkPath = null, needsInstallPermission = false) }
            return
        }
        triggerApkInstall(file)
    }

    fun dismissUpdateDialog() {
        _uiState.update {
            it.copy(
                availableUpdate = null,
                updateDownloadProgress = null,
                needsInstallPermission = false,
            )
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun triggerApkInstall(apkFile: File) {
        when (AppUpdater.launchApkInstaller(getApplication(), apkFile)) {
            InstallResult.LAUNCHED -> {
                _uiState.update { it.copy(needsInstallPermission = false) }
            }
            InstallResult.NEEDS_PERMISSION -> {
                _uiState.update {
                    it.copy(
                        needsInstallPermission = true,
                        snackbarMessage = "Consenti l'installazione da questa app, poi torna indietro",
                    )
                }
            }
            InstallResult.FAILED -> {
                _uiState.update {
                    it.copy(
                        needsInstallPermission = false,
                        snackbarMessage = "Impossibile avviare l'installer dell'APK",
                    )
                }
            }
        }
    }

    private inline fun updateDeck(transform: (DeckState) -> DeckState) {
        _uiState.update { state ->
            val nextDeck = transform(state.deck)
            sessionStore.save(nextDeck)
            state.copy(deck = nextDeck)
        }
    }
}
