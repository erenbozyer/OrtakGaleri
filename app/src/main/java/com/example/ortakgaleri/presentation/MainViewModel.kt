package com.example.ortakgaleri.presentation

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ortakgaleri.data.backend.BackendFactory
import com.example.ortakgaleri.data.facade.TransferFacade
import com.example.ortakgaleri.domain.command.CommandEntry
import com.example.ortakgaleri.domain.command.CommandQueue
import com.example.ortakgaleri.domain.factory.SpaceFactory
import com.example.ortakgaleri.domain.model.LocalPhoto
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.QualityIssue
import com.example.ortakgaleri.domain.model.Role
import com.example.ortakgaleri.domain.model.Space
import com.example.ortakgaleri.domain.model.UserSession
import com.example.ortakgaleri.domain.observer.FolderChannel
import com.example.ortakgaleri.domain.observer.FolderObserver
import com.example.ortakgaleri.domain.observer.GalleryDomainEvent
import com.example.ortakgaleri.domain.repository.GalleryActions
import com.example.ortakgaleri.domain.repository.SessionManager
import com.example.ortakgaleri.domain.repository.SpaceRepository
import com.example.ortakgaleri.domain.strategy.PermanentArchivePolicy
import com.example.ortakgaleri.domain.strategy.Temporary72hPolicy
import com.example.ortakgaleri.domain.time.Clock
import com.example.ortakgaleri.platform.AndroidExifReader
import com.example.ortakgaleri.platform.MediaStoreSaver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

data class MainUiState(
    val session: UserSession? = null,
    val spaces: List<Space> = emptyList(),
    val joinedSpaceIds: Set<String> = emptySet(),
    val selectedSpaceId: String? = null,
    val selectedAlbumId: String? = null,
    val commandEntries: List<CommandEntry> = emptyList(),
    val pendingUpload: Pair<LocalPhoto, List<QualityIssue>>? = null,
    val previewMedia: MediaItem? = null,
    val isUploading: Boolean = false,
    val isDownloadingAll: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val spaceRepository: SpaceRepository,
    private val sessionManager: SessionManager,
    private val galleryActions: GalleryActions,
    private val transferFacade: TransferFacade,
    private val commandQueue: CommandQueue,
    private val backendFactory: BackendFactory,
    private val folderChannel: FolderChannel,
    private val clock: Clock,
    private val exifReader: AndroidExifReader,
    private val mediaStoreSaver: MediaStoreSaver
) : ViewModel(), FolderObserver {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        folderChannel.subscribe(this)
        refreshSpaces()

        viewModelScope.launch {
            spaceRepository.spaces.collect { list ->
                val activeSpaceId = _uiState.value.selectedSpaceId
                val activeSpace = list.firstOrNull { it.id == activeSpaceId }
                val activeAlbumId = _uiState.value.selectedAlbumId
                    ?.takeIf { id -> activeSpace?.rootAlbum?.findAlbum(id) != null }
                    ?: activeSpace?.rootAlbum?.id

                _uiState.update { state ->
                    state.copy(
                        spaces = list,
                        selectedSpaceId = activeSpace?.id,
                        selectedAlbumId = activeAlbumId
                    )
                }
            }
        }

        viewModelScope.launch {
            sessionManager.currentSession.collect { session ->
                _uiState.update { it.copy(session = session) }
            }
        }

        viewModelScope.launch {
            commandQueue.entries.collect { entries ->
                _uiState.update { it.copy(commandEntries = entries) }
            }
        }
    }

    override fun onEvent(event: GalleryDomainEvent) {
        // Repository StateFlow automatically reflects domain updates in UI.
    }

    override fun onCleared() {
        folderChannel.unsubscribe(this)
        super.onCleared()
    }

    fun refreshSpaces() {
        viewModelScope.launch {
            runCatching {
                spaceRepository.syncFromRemote()
            }.onFailure {
                showMessage("Sunucuya bağlanılamadı: ${it.message}", isError = true)
            }
        }
    }

    fun loginAsAdmin(name: String, password: String) {
        if (password != "1234") {
            showMessage("Yönetici şifresi hatalı (Demo şifre: 1234).", isError = true)
            return
        }
        val adminName = name.trim().ifBlank { "Yönetici" }
        sessionManager.login(UserSession("user-admin", adminName, Role.ADMIN))
        _uiState.update { it.copy(selectedSpaceId = null, selectedAlbumId = null, joinedSpaceIds = emptySet()) }
        refreshSpaces()
    }

    fun loginAsGuest(name: String, joinCode: String) {
        viewModelScope.launch {
            val guest = backendFactory.auth().signInAnonymously(name.trim().ifBlank { "Misafir" })
            sessionManager.login(guest)
            runCatching { spaceRepository.syncFromRemote() }
            val trimmedCode = joinCode.trim()
            if (trimmedCode.isNotEmpty()) {
                val space = spaceRepository.findByJoinCode(trimmedCode)
                if (space != null) {
                    _uiState.update { it.copy(joinedSpaceIds = setOf(space.id)) }
                    selectSpace(space.id)
                } else {
                    _uiState.update { it.copy(joinedSpaceIds = emptySet()) }
                    showMessage("'$trimmedCode' kodlu galeri bulunamadı. Doğru kodu girerek katılabilirsiniz.", isError = true)
                }
            } else {
                _uiState.update { it.copy(joinedSpaceIds = emptySet()) }
            }
        }
    }

    fun logout() {
        sessionManager.logout()
        _uiState.update {
            it.copy(
                joinedSpaceIds = emptySet(),
                selectedSpaceId = null,
                selectedAlbumId = null,
                previewMedia = null,
                pendingUpload = null,
                statusMessage = null
            )
        }
    }

    fun selectSpace(spaceId: String) {
        val space = spaceRepository.findSpace(spaceId) ?: return
        _uiState.update {
            it.copy(
                selectedSpaceId = space.id,
                selectedAlbumId = space.rootAlbum.id
            )
        }
    }

    fun backToSpaces() {
        _uiState.update { it.copy(selectedSpaceId = null, selectedAlbumId = null) }
    }

    fun selectAlbum(albumId: String) {
        _uiState.update { it.copy(selectedAlbumId = albumId) }
    }

    fun joinByCode(code: String) {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) {
            showMessage("Lütfen 6 haneli davet kodunu girin.", isError = true)
            return
        }
        viewModelScope.launch {
            runCatching { spaceRepository.syncFromRemote() }
            val space = spaceRepository.findByJoinCode(trimmed)
            if (space == null) {
                showMessage("'$trimmed' koduna ait galeri bulunamadı.", isError = true)
                return@launch
            }
            _uiState.update { it.copy(joinedSpaceIds = it.joinedSpaceIds + space.id) }
            selectSpace(space.id)
        }
    }

    fun createFolder(name: String, temporary72h: Boolean) {
        val session = _uiState.value.session ?: return
        if (!session.role.canManageFolders) {
            showMessage("Klasörü yalnızca Yönetici oluşturabilir.", isError = true)
            return
        }
        viewModelScope.launch {
            runCatching {
                val policy = if (temporary72h) Temporary72hPolicy() else PermanentArchivePolicy()
                val folder = SpaceFactory.createFolder(
                    name = name,
                    createdBy = session.userId,
                    policy = policy
                )
                withContext(Dispatchers.IO) {
                    spaceRepository.saveSpace(folder)
                }
                showMessage("'${folder.name}' oluşturuldu (Davet Kodu: ${folder.joinCode}).", isError = false)
            }.onFailure {
                showMessage(it.message ?: "Klasör oluşturulamadı.", isError = true)
            }
        }
    }

    fun createEvent(name: String, durationHours: Long, temporary72h: Boolean) {
        val session = _uiState.value.session ?: return
        if (!session.role.canManageFolders) {
            showMessage("Etkinliği yalnızca Yönetici oluşturabilir.", isError = true)
            return
        }
        viewModelScope.launch {
            runCatching {
                val now = clock.now()
                val policy = if (temporary72h) Temporary72hPolicy() else PermanentArchivePolicy()
                val event = SpaceFactory.createEvent {
                    name(name)
                    createdBy(session.userId)
                    startsAt(now)
                    endsAt(now.plus(Duration.ofHours(durationHours.coerceAtLeast(1))))
                    evaluationTime(now)
                    storagePolicy(policy)
                }
                withContext(Dispatchers.IO) {
                    spaceRepository.saveSpace(event)
                }
                showMessage("'${event.name}' etkinliği oluşturuldu (Kod: ${event.joinCode}).", isError = false)
            }.onFailure {
                showMessage(it.message ?: "Etkinlik oluşturulamadı.", isError = true)
            }
        }
    }

    fun deleteSpace(spaceId: String) {
        viewModelScope.launch {
            runCatching {
                galleryActions.deleteSpace(spaceId)
                if (_uiState.value.selectedSpaceId == spaceId) {
                    backToSpaces()
                }
                showMessage("Klasör silindi.", isError = false)
            }.onFailure {
                showMessage(it.message ?: "Klasör silinemedi.", isError = true)
            }
        }
    }

    fun createSubAlbum(name: String) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        val albumId = _uiState.value.selectedAlbumId ?: return
        viewModelScope.launch {
            runCatching {
                val created = galleryActions.createSubAlbum(spaceId, albumId, name)
                _uiState.update { it.copy(selectedAlbumId = created.id) }
                showMessage("'${created.name}' alt albümü oluşturuldu.", isError = false)
            }.onFailure {
                showMessage(it.message ?: "Alt albüm oluşturulamadı.", isError = true)
            }
        }
    }

    fun uploadDevicePhotos(uris: List<Uri>) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        val albumId = _uiState.value.selectedAlbumId ?: return
        if (uris.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true) }
            var uploadedCount = 0
            var firstFlagged: Pair<LocalPhoto, List<QualityIssue>>? = null
            var lastError: String? = null

            for (uri in uris) {
                runCatching {
                    val photo = withContext(Dispatchers.IO) { exifReader.readPhoto(uri) }
                    val issues = transferFacade.checkQuality(spaceId, listOf(photo))
                    if (issues.isNotEmpty() && uris.size == 1) {
                        firstFlagged = photo to issues
                    } else {
                        galleryActions.uploadPhoto(spaceId, albumId, photo)
                        uploadedCount++
                    }
                }.onFailure {
                    lastError = it.message
                }
            }

            _uiState.update {
                it.copy(
                    isUploading = false,
                    pendingUpload = firstFlagged ?: it.pendingUpload
                )
            }

            if (firstFlagged == null) {
                if (uploadedCount > 0) {
                    val msg = if (uploadedCount == 1) "Fotoğraf yüklendi."
                    else "$uploadedCount fotoğraf yüklendi."
                    showMessage(msg, isError = false)
                } else if (lastError != null) {
                    showMessage("Yükleme hatası: $lastError", isError = true)
                }
            }
        }
    }

    fun confirmPendingUpload() {
        val photo = _uiState.value.pendingUpload?.first ?: return
        _uiState.update { it.copy(pendingUpload = null) }
        viewModelScope.launch { performUpload(photo) }
    }

    fun dismissPendingUpload() {
        _uiState.update { it.copy(pendingUpload = null) }
    }

    private suspend fun performUpload(photo: LocalPhoto) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        val albumId = _uiState.value.selectedAlbumId ?: return
        runCatching {
            galleryActions.uploadPhoto(spaceId, albumId, photo)
            showMessage("'${photo.fileName}' yüklendi.", isError = false)
        }.onFailure {
            showMessage(it.message ?: "Yükleme başarısız.", isError = true)
        }
    }

    fun downloadAllInCurrentSpace() {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        val space = spaceRepository.findSpace(spaceId) ?: return
        val total = space.rootAlbum.flattenMedia().size
        if (total == 0) {
            showMessage("Bu klasörde indirilecek fotoğraf yok.", isError = true)
            return
        }

        _uiState.update { it.copy(isDownloadingAll = true) }
        val savedCount = AtomicInteger(0)
        val finishedCount = AtomicInteger(0)

        transferFacade.enqueueDownloadAllInSpace(spaceId) { media, bytes ->
            val ok = withContext(Dispatchers.IO) {
                mediaStoreSaver.saveToGallery(space.name, media, bytes)
            }
            if (ok) savedCount.incrementAndGet()
            if (finishedCount.incrementAndGet() == total) {
                _uiState.update { it.copy(isDownloadingAll = false) }
                showMessage(
                    "${savedCount.get()}/$total fotoğraf cihaz galerisine (Pictures/OrtakGaleri/${space.name}) indirildi.",
                    isError = false
                )
            }
        }
    }

    fun downloadSinglePhoto(media: MediaItem) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        val space = spaceRepository.findSpace(spaceId) ?: return
        viewModelScope.launch {
            runCatching {
                val bytes = galleryActions.downloadOriginal(spaceId, media.id)
                val saved = withContext(Dispatchers.IO) {
                    mediaStoreSaver.saveToGallery(space.name, media, bytes)
                }
                val refreshed = spaceRepository.findSpace(spaceId)?.rootAlbum?.findMedia(media.id)
                _uiState.update {
                    it.copy(previewMedia = if (it.previewMedia?.id == media.id) refreshed else it.previewMedia)
                }
                if (saved) {
                    showMessage("'${media.name}' galeriye kaydedildi.", isError = false)
                } else {
                    showMessage("Galeriye kaydedilemedi.", isError = true)
                }
            }.onFailure {
                showMessage(it.message ?: "İndirme başarısız.", isError = true)
            }
        }
    }

    fun openPreview(media: MediaItem) {
        _uiState.update { it.copy(previewMedia = media) }
    }

    fun closePreview() {
        _uiState.update { it.copy(previewMedia = null) }
    }

    fun addReaction(mediaId: String, code: String) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        viewModelScope.launch {
            runCatching {
                galleryActions.addReaction(spaceId, mediaId, code)
                val updated = spaceRepository.findSpace(spaceId)?.rootAlbum?.findMedia(mediaId)
                _uiState.update {
                    it.copy(previewMedia = if (it.previewMedia?.id == mediaId) updated else it.previewMedia)
                }
            }.onFailure {
                showMessage(it.message ?: "Reaksiyon eklenemedi.", isError = true)
            }
        }
    }

    fun deleteMedia(mediaId: String) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        viewModelScope.launch {
            runCatching {
                galleryActions.deleteMedia(spaceId, mediaId)
                _uiState.update { it.copy(previewMedia = null) }
                showMessage("Fotoğraf silindi.", isError = false)
            }.onFailure {
                showMessage(it.message ?: "Fotoğraf silinemedi.", isError = true)
            }
        }
    }

    fun dismissMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun showMessage(message: String, isError: Boolean) {
        _uiState.update { it.copy(statusMessage = message, isError = isError) }
    }
}
