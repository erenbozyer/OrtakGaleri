package com.example.ortakgaleri.presentation

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ortakgaleri.data.backend.BackendFactory
import com.example.ortakgaleri.data.facade.TransferFacade
import com.example.ortakgaleri.data.proxy.OriginalMediaProxyManager
import com.example.ortakgaleri.domain.command.CommandEntry
import com.example.ortakgaleri.domain.command.CommandQueue
import com.example.ortakgaleri.domain.factory.SpaceFactory
import com.example.ortakgaleri.domain.log.PatternLogEntry
import com.example.ortakgaleri.domain.log.PatternTraceRecorder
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
import com.example.ortakgaleri.domain.strategy.EngagementScorer
import com.example.ortakgaleri.domain.strategy.PermanentArchivePolicy
import com.example.ortakgaleri.domain.strategy.ReactionFirstScorer
import com.example.ortakgaleri.domain.strategy.Temporary72hPolicy
import com.example.ortakgaleri.domain.strategy.WeightedEngagementScorer
import com.example.ortakgaleri.domain.time.MutableClock
import com.example.ortakgaleri.platform.AndroidExifReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

data class MainUiState(
    val spaces: List<Space> = emptyList(),
    val selectedSpaceId: String? = null,
    val selectedAlbumId: String? = null,
    val session: UserSession = UserSession("user-admin", "Ahmet (Yönetici)", Role.ADMIN),
    val currentNow: Instant = Instant.now(),
    val backendProvider: String = "",
    val commandEntries: List<CommandEntry> = emptyList(),
    val cachedMediaIds: Set<String> = emptySet(),
    val patternLogs: List<PatternLogEntry> = emptyList(),
    val selectedScorer: EngagementScorer = WeightedEngagementScorer(),
    val topTen: List<Pair<MediaItem, Int>> = emptyList(),
    val triageIndex: Int = 0,
    val pendingUpload: Pair<LocalPhoto, List<QualityIssue>>? = null,
    val previewMedia: MediaItem? = null,
    val previewOriginalBytesCount: Int? = null,
    val lastUploadTrace: List<String> = emptyList(),
    val bannerMessage: String? = null,
    val isErrorBanner: Boolean = false
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val spaceRepository: SpaceRepository,
    private val sessionManager: SessionManager,
    private val galleryActions: GalleryActions,
    private val transferFacade: TransferFacade,
    private val originalProxy: OriginalMediaProxyManager,
    private val commandQueue: CommandQueue,
    private val backendFactory: BackendFactory,
    private val folderChannel: FolderChannel,
    private val clock: MutableClock,
    private val traceRecorder: PatternTraceRecorder,
    private val exifReader: AndroidExifReader
) : ViewModel(), FolderObserver {

    private var sampleCounter = 1
    private val scorers: List<EngagementScorer> = listOf(
        WeightedEngagementScorer(),
        ReactionFirstScorer()
    )

    private val _uiState = MutableStateFlow(
        MainUiState(
            currentNow = clock.now(),
            backendProvider = backendFactory.providerName
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        folderChannel.subscribe(this)
        traceRecorder.record(
            timestamp = clock.now(),
            patternName = "Abstract Factory",
            component = backendFactory::class.simpleName ?: "BackendFactory",
            detail = "Sağlayıcı başlatıldı: ${backendFactory.providerName}"
        )
        traceRecorder.record(
            timestamp = clock.now(),
            patternName = "Observer",
            component = "FolderChannel",
            detail = "MainViewModel kanala abone oldu (abone=${folderChannel.observerCount()})"
        )

        viewModelScope.launch {
            spaceRepository.spaces.collect { list ->
                val activeSpaceId = _uiState.value.selectedSpaceId ?: list.firstOrNull()?.id
                val activeSpace = list.firstOrNull { it.id == activeSpaceId }
                val activeAlbumId = _uiState.value.selectedAlbumId
                    ?.takeIf { id -> activeSpace?.rootAlbum?.findAlbum(id) != null }
                    ?: activeSpace?.rootAlbum?.id

                _uiState.update { state ->
                    state.copy(
                        spaces = list,
                        selectedSpaceId = activeSpaceId,
                        selectedAlbumId = activeAlbumId,
                        topTen = computeTopTen(activeSpaceId, state.selectedScorer),
                        cachedMediaIds = originalProxy.cachedIds(),
                        patternLogs = traceRecorder.snapshot()
                    )
                }
            }
        }

        viewModelScope.launch {
            sessionManager.currentSession.collect { session ->
                _uiState.update { it.copy(session = session, patternLogs = traceRecorder.snapshot()) }
            }
        }

        viewModelScope.launch {
            commandQueue.entries.collect { entries ->
                _uiState.update {
                    it.copy(
                        commandEntries = entries,
                        cachedMediaIds = originalProxy.cachedIds(),
                        patternLogs = traceRecorder.snapshot()
                    )
                }
            }
        }
    }

    override fun onEvent(event: GalleryDomainEvent) {
        val summary = when (event) {
            is GalleryDomainEvent.MediaAdded -> "Observer: Yeni fotoğraf '${event.mediaItem.name}' eklendi"
            is GalleryDomainEvent.AlbumCreated -> "Observer: Yeni alt albüm '${event.name}' oluşturuldu"
            is GalleryDomainEvent.ReactionAdded -> "Observer: ${event.reaction.type.emoji} reaksiyonu eklendi"
            is GalleryDomainEvent.MediaDeleted -> "Observer: Medya silindi (${event.mediaId})"
            is GalleryDomainEvent.EventStateChanged ->
                "Observer: Durum ${event.previousState.name} -> ${event.newState.name}"
        }
        traceRecorder.record(clock.now(), "Observer", "MainViewModel", summary)
        _uiState.update { it.copy(patternLogs = traceRecorder.snapshot()) }
    }

    override fun onCleared() {
        folderChannel.unsubscribe(this)
        super.onCleared()
    }

    fun switchRole(role: Role) {
        val session = when (role) {
            Role.ADMIN -> UserSession("user-admin", "Ahmet (Yönetici)", Role.ADMIN)
            Role.UPLOADER -> UserSession("user-uploader", "Zeynep (Yükleyici)", Role.UPLOADER)
            Role.VIEWER -> UserSession("user-viewer", "Mert (İzleyici)", Role.VIEWER)
            Role.GUEST -> UserSession("guest-demo", "Misafir Konuk", Role.GUEST)
        }
        sessionManager.switchRole(session)
        showMessage("Aktif rol: ${session.displayName}", isError = false)
    }

    fun advanceClockHours(hours: Long) {
        clock.advanceBy(Duration.ofHours(hours))
        spaceRepository.refreshEventStates()
        _uiState.update {
            it.copy(
                currentNow = clock.now(),
                patternLogs = traceRecorder.snapshot()
            )
        }
        showMessage("Saat +${hours}s ilerletildi (State geçişleri kontrol edildi).", isError = false)
    }

    fun resetClock() {
        clock.reset()
        spaceRepository.refreshEventStates()
        _uiState.update {
            it.copy(
                currentNow = clock.now(),
                patternLogs = traceRecorder.snapshot()
            )
        }
        showMessage("Saat başlangıç zamanına sıfırlandı.", isError = false)
    }

    fun selectSpace(spaceId: String) {
        val space = spaceRepository.findSpace(spaceId) ?: return
        _uiState.update { state ->
            state.copy(
                selectedSpaceId = space.id,
                selectedAlbumId = space.rootAlbum.id,
                topTen = computeTopTen(space.id, state.selectedScorer),
                triageIndex = 0
            )
        }
    }

    fun selectAlbum(albumId: String) {
        _uiState.update { it.copy(selectedAlbumId = albumId) }
    }

    fun createFolder(name: String, temporary72h: Boolean) {
        runCatching {
            val policy = if (temporary72h) Temporary72hPolicy() else PermanentArchivePolicy()
            val folder = SpaceFactory.createFolder(
                name = name,
                createdBy = _uiState.value.session.userId,
                policy = policy
            )
            spaceRepository.saveSpace(folder)
            traceRecorder.record(
                clock.now(),
                "Factory Method",
                "SpaceFactory",
                "Klasör oluşturuldu: '${folder.name}' (kod=${folder.joinCode}, politika=${policy.displayName})"
            )
            selectSpace(folder.id)
            showMessage("Klasör '${folder.name}' (Kod: ${folder.joinCode}) oluşturuldu.", isError = false)
        }.onFailure {
            showMessage(it.message ?: "Klasör oluşturulamadı.", isError = true)
        }
    }

    fun createEvent(name: String, startsInHours: Long, durationHours: Long, temporary72h: Boolean) {
        runCatching {
            val now = clock.now()
            val startsAt = now.plus(Duration.ofHours(startsInHours))
            val endsAt = startsAt.plus(Duration.ofHours(durationHours))
            val policy = if (temporary72h) Temporary72hPolicy() else PermanentArchivePolicy()

            val event = SpaceFactory.createEvent {
                name(name)
                createdBy(_uiState.value.session.userId)
                startsAt(startsAt)
                endsAt(endsAt)
                evaluationTime(now)
                storagePolicy(policy)
            }
            spaceRepository.saveSpace(event)
            traceRecorder.record(
                clock.now(),
                "Builder + Factory",
                "EventBuilder",
                "Etkinlik kuruldu: '${event.name}' (durum=${event.state.name}, kod=${event.joinCode})"
            )
            selectSpace(event.id)
            showMessage("Etkinlik '${event.name}' (${event.state.name}, Kod: ${event.joinCode}) hazır.", isError = false)
        }.onFailure {
            showMessage(it.message ?: "Etkinlik oluşturulamadı.", isError = true)
        }
    }

    fun joinByCode(code: String, guestName: String) {
        viewModelScope.launch {
            val space = spaceRepository.findByJoinCode(code)
            if (space == null) {
                showMessage("Kod '$code' ile eşleşen klasör/etkinlik bulunamadı.", isError = true)
                return@launch
            }
            val guest = backendFactory.auth().signInAnonymously(guestName)
            sessionManager.switchRole(guest)
            selectSpace(space.id)
            traceRecorder.record(
                clock.now(),
                "Abstract Factory",
                "FakeAuthService",
                "Anonim misafir '${guest.displayName}' kod '$code' ile '${space.name}' odasına katıldı"
            )
            showMessage("'${space.name}' odasına misafir olarak katıldınız.", isError = false)
        }
    }

    fun createSubAlbum(name: String) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        val albumId = _uiState.value.selectedAlbumId ?: return
        viewModelScope.launch {
            runCatching {
                val created = galleryActions.createSubAlbum(spaceId, albumId, name)
                _uiState.update { it.copy(selectedAlbumId = created.id, patternLogs = traceRecorder.snapshot()) }
                showMessage("Alt albüm '${created.name}' eklendi.", isError = false)
            }.onFailure {
                showMessage(it.message ?: "Alt albüm oluşturulamadı.", isError = true)
            }
        }
    }

    fun prepareSampleUpload(lowResolution: Boolean = false, duplicate: Boolean = false) {
        val photo = exifReader.createSamplePhoto(
            index = sampleCounter++,
            lowResolution = lowResolution,
            duplicateExisting = duplicate
        )
        evaluateAndUpload(photo)
    }

    fun prepareDevicePhotoUpload(uri: Uri) {
        runCatching {
            val photo = exifReader.readPhoto(uri)
            evaluateAndUpload(photo)
        }.onFailure {
            showMessage("Fotoğraf okunamadı: ${it.message}", isError = true)
        }
    }

    private fun evaluateAndUpload(photo: LocalPhoto) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        val issues = transferFacade.checkQuality(spaceId, listOf(photo))
        if (issues.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    pendingUpload = photo to issues,
                    patternLogs = traceRecorder.snapshot()
                )
            }
        } else {
            executeImmediateUpload(photo)
        }
    }

    fun dismissPendingUpload() {
        _uiState.update { it.copy(pendingUpload = null) }
    }

    fun confirmPendingUpload(delayed: Boolean = false) {
        val photo = _uiState.value.pendingUpload?.first ?: return
        _uiState.update { it.copy(pendingUpload = null) }
        if (delayed) {
            enqueueDelayedUpload(photo)
        } else {
            executeImmediateUpload(photo)
        }
    }

    fun enqueueDelayedUpload(photo: LocalPhoto) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        val albumId = _uiState.value.selectedAlbumId ?: return
        transferFacade.enqueueUpload(spaceId, albumId, photo, Duration.ofSeconds(10))
        _uiState.update { it.copy(patternLogs = traceRecorder.snapshot()) }
        showMessage("Yükleme 10 sn gecikmeyle kuyruğa alındı (Kuyruktan iptal edebilirsin).", isError = false)
    }

    private fun executeImmediateUpload(photo: LocalPhoto) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        val albumId = _uiState.value.selectedAlbumId ?: return
        viewModelScope.launch {
            runCatching {
                val result = galleryActions.uploadPhoto(spaceId, albumId, photo)
                _uiState.update {
                    it.copy(
                        lastUploadTrace = result.pipelineTrace,
                        patternLogs = traceRecorder.snapshot()
                    )
                }
                showMessage("'${photo.fileName}' Decorator hattından yüklendi.", isError = false)
            }.onFailure {
                _uiState.update { state -> state.copy(patternLogs = traceRecorder.snapshot()) }
                showMessage(it.message ?: "Yükleme engellendi.", isError = true)
            }
        }
    }

    fun openMediaPreview(item: MediaItem) {
        val isCached = originalProxy.isCached(item.id)
        traceRecorder.record(
            clock.now(),
            "Proxy",
            "OriginalMediaProxy",
            "Önizleme açıldı: ${item.name} (önbellekte=${if (isCached) "EVET" else "HAYIR - sadece thumbnail"})"
        )
        _uiState.update {
            it.copy(
                previewMedia = item,
                previewOriginalBytesCount = null,
                cachedMediaIds = originalProxy.cachedIds(),
                patternLogs = traceRecorder.snapshot()
            )
        }
    }

    fun closeMediaPreview() {
        _uiState.update { it.copy(previewMedia = null, previewOriginalBytesCount = null) }
    }

    fun downloadOriginalNow(item: MediaItem) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        viewModelScope.launch {
            runCatching {
                val bytes = galleryActions.downloadOriginal(spaceId, item.id)
                val refreshed = spaceRepository.findSpace(spaceId)?.rootAlbum?.findMedia(item.id) ?: item
                _uiState.update {
                    it.copy(
                        previewMedia = refreshed,
                        previewOriginalBytesCount = bytes.size,
                        cachedMediaIds = originalProxy.cachedIds(),
                        patternLogs = traceRecorder.snapshot()
                    )
                }
                showMessage("Orijinal dosya indirildi ve Proxy önbelleğine alındı (${bytes.size} B).", isError = false)
            }.onFailure {
                _uiState.update { state -> state.copy(patternLogs = traceRecorder.snapshot()) }
                showMessage(it.message ?: "İndirme başarısız.", isError = true)
            }
        }
    }

    fun enqueueTriageDownload(item: MediaItem) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        transferFacade.enqueueDownload(spaceId, item)
        nextTriageItem()
        showMessage("'${item.name}' indirme kuyruğuna eklendi (Command).", isError = false)
    }

    fun nextTriageItem() {
        _uiState.update { it.copy(triageIndex = it.triageIndex + 1) }
    }

    fun cancelCommand(commandId: String) {
        commandQueue.cancel(commandId)
        _uiState.update { it.copy(patternLogs = traceRecorder.snapshot()) }
    }

    fun retryCommand(commandId: String) {
        commandQueue.retry(commandId)
        _uiState.update { it.copy(patternLogs = traceRecorder.snapshot()) }
    }

    fun addReaction(mediaId: String, code: String) {
        val spaceId = _uiState.value.selectedSpaceId ?: return
        viewModelScope.launch {
            runCatching {
                galleryActions.addReaction(spaceId, mediaId, code)
                val updated = spaceRepository.findSpace(spaceId)?.rootAlbum?.findMedia(mediaId)
                _uiState.update {
                    it.copy(
                        previewMedia = if (it.previewMedia?.id == mediaId) updated else it.previewMedia,
                        patternLogs = traceRecorder.snapshot()
                    )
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
                _uiState.update {
                    it.copy(
                        previewMedia = null,
                        patternLogs = traceRecorder.snapshot()
                    )
                }
                showMessage("Medya silindi.", isError = false)
            }.onFailure {
                _uiState.update { state -> state.copy(patternLogs = traceRecorder.snapshot()) }
                showMessage(it.message ?: "Silme engellendi.", isError = true)
            }
        }
    }

    fun toggleScorer() {
        val next = if (_uiState.value.selectedScorer.id == scorers[0].id) scorers[1] else scorers[0]
        _uiState.update { state ->
            state.copy(
                selectedScorer = next,
                topTen = computeTopTen(state.selectedSpaceId, next),
                patternLogs = traceRecorder.snapshot()
            )
        }
    }

    fun clearLogs() {
        traceRecorder.clear()
        _uiState.update { it.copy(patternLogs = emptyList()) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    private fun computeTopTen(spaceId: String?, scorer: EngagementScorer): List<Pair<MediaItem, Int>> {
        if (spaceId == null) return emptyList()
        return transferFacade.rankTopTen(spaceId, scorer)
    }

    private fun showMessage(message: String, isError: Boolean) {
        _uiState.update { it.copy(bannerMessage = message, isErrorBanner = isError) }
    }
}
