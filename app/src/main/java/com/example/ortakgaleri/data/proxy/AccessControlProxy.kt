package com.example.ortakgaleri.data.proxy

import com.example.ortakgaleri.data.backend.BackendFactory
import com.example.ortakgaleri.domain.log.PatternTraceRecorder
import com.example.ortakgaleri.domain.model.Album
import com.example.ortakgaleri.domain.model.Event
import com.example.ortakgaleri.domain.model.LocalPhoto
import com.example.ortakgaleri.domain.model.Reaction
import com.example.ortakgaleri.domain.model.ReactionFlyweightFactory
import com.example.ortakgaleri.domain.model.Role
import com.example.ortakgaleri.domain.model.UploadContext
import com.example.ortakgaleri.domain.model.UploadResult
import com.example.ortakgaleri.domain.observer.GalleryDomainEvent
import com.example.ortakgaleri.domain.repository.GalleryActions
import com.example.ortakgaleri.domain.repository.MediaUploader
import com.example.ortakgaleri.domain.repository.SessionManager
import com.example.ortakgaleri.domain.repository.SpaceRepository
import com.example.ortakgaleri.domain.time.Clock
import java.util.UUID

class AccessDeniedException(message: String) : SecurityException(message)

/**
 * RealSubject performing gallery operations without permission or state checks.
 */
class RealGalleryActions(
    private val backendFactory: BackendFactory,
    private val spaceRepository: SpaceRepository,
    private val uploader: MediaUploader,
    private val originalProxy: OriginalMediaProxyManager,
    private val sessionManager: SessionManager,
    private val clock: Clock,
    private val traceRecorder: PatternTraceRecorder? = null
) : GalleryActions {

    override suspend fun createSubAlbum(spaceId: String, parentAlbumId: String, name: String): Album {
        require(name.isNotBlank()) { "Alt albüm adı boş olamaz." }
        val space = spaceRepository.findSpace(spaceId)
            ?: throw IllegalArgumentException("Alan bulunamadı: $spaceId")
        val parent = space.rootAlbum.findAlbum(parentAlbumId) ?: space.rootAlbum
        val newAlbum = Album(
            id = "alb-" + UUID.randomUUID().toString().take(8),
            name = name.trim(),
            parentId = parent.id
        )
        parent.add(newAlbum)
        spaceRepository.saveSpace(space)
        backendFactory.realtime().broadcast(
            GalleryDomainEvent.AlbumCreated(spaceId, parent.id, newAlbum.id, newAlbum.name)
        )
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Composite + Observer",
            component = "RealGalleryActions",
            detail = "Alt albüm eklendi: '${newAlbum.name}' -> '${parent.name}'"
        )
        return newAlbum
    }

    override suspend fun uploadPhoto(spaceId: String, albumId: String, photo: LocalPhoto): UploadResult {
        val space = spaceRepository.findSpace(spaceId)
            ?: throw IllegalArgumentException("Alan bulunamadı: $spaceId")
        val session = sessionManager.currentSession.value
        val ctx = UploadContext(
            targetSpaceId = spaceId,
            targetAlbumId = albumId,
            uploaderId = session.userId,
            policy = space.storagePolicy,
            now = clock.now()
        )
        val result = uploader.upload(photo, ctx)
        val targetAlbum = space.rootAlbum.findAlbum(albumId) ?: space.rootAlbum
        targetAlbum.add(result.mediaItem)
        spaceRepository.saveSpace(space)
        backendFactory.realtime().broadcast(
            GalleryDomainEvent.MediaAdded(spaceId, targetAlbum.id, result.mediaItem)
        )
        return result
    }

    override suspend fun deleteMedia(spaceId: String, mediaId: String) {
        val space = spaceRepository.findSpace(spaceId)
            ?: throw IllegalArgumentException("Alan bulunamadı: $spaceId")
        val media = space.rootAlbum.findMedia(mediaId) ?: return
        backendFactory.storage().delete(media.originalUrl)
        space.rootAlbum.remove(mediaId)
        spaceRepository.saveSpace(space)
        backendFactory.realtime().broadcast(
            GalleryDomainEvent.MediaDeleted(spaceId, mediaId)
        )
    }

    override suspend fun downloadOriginal(spaceId: String, mediaId: String): ByteArray {
        val space = spaceRepository.findSpace(spaceId)
            ?: throw IllegalArgumentException("Alan bulunamadı: $spaceId")
        val media = space.rootAlbum.findMedia(mediaId)
            ?: throw IllegalArgumentException("Medya bulunamadı: $mediaId")
        val bytes = originalProxy.loadOriginalBytes(media)
        val updated = media.copy(downloadCount = media.downloadCount + 1)
        spaceRepository.updateMedia(spaceId, updated)
        spaceRepository.saveSpace(space)
        return bytes
    }

    override suspend fun addReaction(spaceId: String, mediaId: String, reactionCode: String): Reaction {
        val space = spaceRepository.findSpace(spaceId)
            ?: throw IllegalArgumentException("Alan bulunamadı: $spaceId")
        val media = space.rootAlbum.findMedia(mediaId)
            ?: throw IllegalArgumentException("Medya bulunamadı: $mediaId")
        val type = ReactionFlyweightFactory.get(reactionCode)
        val reaction = Reaction(
            userId = sessionManager.currentSession.value.userId,
            type = type,
            createdAt = clock.now()
        )
        val updated = media.copy(reactions = media.reactions + reaction)
        spaceRepository.updateMedia(spaceId, updated)
        spaceRepository.saveSpace(space)
        backendFactory.realtime().broadcast(
            GalleryDomainEvent.ReactionAdded(spaceId, mediaId, reaction)
        )
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Flyweight + Observer",
            component = "ReactionFlyweightFactory",
            detail = "Paylaşılan '${type.emoji}' (${type.code}) eklendi (havuz=${ReactionFlyweightFactory.poolSize()})"
        )
        return reaction
    }
}

/**
 * Protection Proxy pattern: Enforces Role permissions & EventState lifecycle rules
 * before delegating to RealGalleryActions.
 */
class AccessControlProxy(
    private val delegate: GalleryActions,
    private val sessionManager: SessionManager,
    private val spaceRepository: SpaceRepository,
    private val clock: Clock,
    private val traceRecorder: PatternTraceRecorder? = null
) : GalleryActions {

    override suspend fun createSubAlbum(spaceId: String, parentAlbumId: String, name: String): Album {
        val session = sessionManager.currentSession.value
        if (!session.role.canUpload) {
            deny("createSubAlbum", "${session.role.displayName} rolü alt albüm oluşturamaz.")
        }
        return delegate.createSubAlbum(spaceId, parentAlbumId, name)
    }

    override suspend fun uploadPhoto(spaceId: String, albumId: String, photo: LocalPhoto): UploadResult {
        val session = sessionManager.currentSession.value
        if (!session.role.canUpload) {
            deny("uploadPhoto", "${session.role.displayName} rolü fotoğraf yükleyemez.")
        }
        val space = spaceRepository.findSpace(spaceId)
        if (space is Event) {
            if (!space.state.canUpload()) {
                deny("uploadPhoto", "Etkinlik '${space.state.name}' durumunda; yükleme kapalı.")
            }
            if (session.role == Role.GUEST && !space.allowGuestUpload) {
                deny("uploadPhoto", "Bu etkinlikte misafir yüklemesi kapalı.")
            }
        }
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Proxy",
            component = "AccessControlProxy",
            detail = "Yükleme izni verildi: ${session.displayName} (${session.role.displayName})"
        )
        return delegate.uploadPhoto(spaceId, albumId, photo)
    }

    override suspend fun deleteMedia(spaceId: String, mediaId: String) {
        val session = sessionManager.currentSession.value
        if (!session.role.canDelete) {
            deny("deleteMedia", "${session.role.displayName} rolü medya silemez (sadece Yönetici).")
        }
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Proxy",
            component = "AccessControlProxy",
            detail = "Silme izni verildi: ${session.displayName}"
        )
        delegate.deleteMedia(spaceId, mediaId)
    }

    override suspend fun downloadOriginal(spaceId: String, mediaId: String): ByteArray {
        val space = spaceRepository.findSpace(spaceId)
        if (space is Event && !space.state.canDownload()) {
            deny("downloadOriginal", "Etkinlik '${space.state.name}' durumunda; indirme kapalı.")
        }
        return delegate.downloadOriginal(spaceId, mediaId)
    }

    override suspend fun addReaction(spaceId: String, mediaId: String, reactionCode: String): Reaction {
        val space = spaceRepository.findSpace(spaceId)
        if (space is Event && !space.state.canView()) {
            deny("addReaction", "Etkinlik süresi doldu; reaksiyon eklenemez.")
        }
        return delegate.addReaction(spaceId, mediaId, reactionCode)
    }

    private fun deny(action: String, reason: String): Nothing {
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Proxy",
            component = "AccessControlProxy",
            detail = "ENGEL ($action): $reason"
        )
        throw AccessDeniedException(reason)
    }
}
