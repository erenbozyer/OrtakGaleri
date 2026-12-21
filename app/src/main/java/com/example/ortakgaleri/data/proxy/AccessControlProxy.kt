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
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            backendFactory.remote().upsertAlbum(spaceId, newAlbum)
        }
        spaceRepository.notifySpaceMutated(spaceId)
        backendFactory.realtime().broadcast(
            GalleryDomainEvent.AlbumCreated(spaceId, parent.id, newAlbum.id, newAlbum.name)
        )
        return newAlbum
    }

    override suspend fun uploadPhoto(spaceId: String, albumId: String, photo: LocalPhoto): UploadResult {
        val space = spaceRepository.findSpace(spaceId)
            ?: throw IllegalArgumentException("Alan bulunamadı: $spaceId")
        val session = sessionManager.currentSession.value
            ?: throw AccessDeniedException("Önce giriş yapmalısınız.")
        val ctx = UploadContext(
            targetSpaceId = spaceId,
            targetAlbumId = albumId,
            uploaderId = session.userId,
            policy = space.storagePolicy,
            now = clock.now(),
            exifSummary = mapOf("Yükleyen" to session.displayName)
        )
        val enrichedPhoto = photo.copy(
            exifTags = linkedMapOf<String, String>().apply {
                putAll(photo.exifTags)
                put("Yükleyen", session.displayName)
            }
        )
        val result = uploader.upload(enrichedPhoto, ctx)
        val targetAlbum = space.rootAlbum.findAlbum(albumId) ?: space.rootAlbum
        targetAlbum.add(result.mediaItem)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            backendFactory.remote().appendMedia(spaceId, targetAlbum.id, result.mediaItem)
        }
        spaceRepository.notifySpaceMutated(spaceId)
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
        backendFactory.storage().delete(media.thumbnailUrl)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            backendFactory.remote().deleteMedia(mediaId)
        }
        space.rootAlbum.remove(mediaId)
        spaceRepository.notifySpaceMutated(spaceId)
        backendFactory.realtime().broadcast(
            GalleryDomainEvent.MediaDeleted(spaceId, mediaId)
        )
    }

    override suspend fun deleteSpace(spaceId: String) {
        val space = spaceRepository.findSpace(spaceId) ?: return
        space.rootAlbum.flattenMedia().forEach { media ->
            backendFactory.storage().delete(media.originalUrl)
            backendFactory.storage().delete(media.thumbnailUrl)
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            spaceRepository.deleteSpace(spaceId)
        }
    }

    override suspend fun downloadOriginal(spaceId: String, mediaId: String): ByteArray {
        val space = spaceRepository.findSpace(spaceId)
            ?: throw IllegalArgumentException("Alan bulunamadı: $spaceId")
        val media = space.rootAlbum.findMedia(mediaId)
            ?: throw IllegalArgumentException("Medya bulunamadı: $mediaId")
        val bytes = originalProxy.loadOriginalBytes(media)
        val updated = media.copy(downloadCount = media.downloadCount + 1)
        spaceRepository.updateMedia(spaceId, updated)
        return bytes
    }

    override suspend fun addReaction(spaceId: String, mediaId: String, reactionCode: String): Reaction {
        val space = spaceRepository.findSpace(spaceId)
            ?: throw IllegalArgumentException("Alan bulunamadı: $spaceId")
        val media = space.rootAlbum.findMedia(mediaId)
            ?: throw IllegalArgumentException("Medya bulunamadı: $mediaId")
        val session = sessionManager.currentSession.value
            ?: throw AccessDeniedException("Önce giriş yapmalısınız.")
        val type = ReactionFlyweightFactory.get(reactionCode)
        val reaction = Reaction(
            userId = session.userId,
            type = type,
            createdAt = clock.now()
        )
        val updated = media.copy(reactions = media.reactions + reaction)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            backendFactory.remote().addReaction(mediaId, reaction)
        }
        spaceRepository.updateMedia(spaceId, updated)
        backendFactory.realtime().broadcast(
            GalleryDomainEvent.ReactionAdded(spaceId, mediaId, reaction)
        )
        return reaction
    }
}

/**
 * Protection Proxy pattern: Enforces Role permissions (Admin / Guest) & EventState lifecycle rules
 * before delegating to RealGalleryActions.
 */
class AccessControlProxy(
    private val delegate: GalleryActions,
    private val sessionManager: SessionManager,
    private val spaceRepository: SpaceRepository,
    private val clock: Clock,
    private val traceRecorder: PatternTraceRecorder? = null
) : GalleryActions {

    private fun requireSession() =
        sessionManager.currentSession.value ?: deny("auth", "Bu işlem için giriş yapmalısınız.")

    override suspend fun createSubAlbum(spaceId: String, parentAlbumId: String, name: String): Album {
        val session = requireSession()
        if (!session.role.canManageFolders) {
            deny("createSubAlbum", "Alt albümü yalnızca Yönetici oluşturabilir.")
        }
        return delegate.createSubAlbum(spaceId, parentAlbumId, name)
    }

    override suspend fun uploadPhoto(spaceId: String, albumId: String, photo: LocalPhoto): UploadResult {
        val session = requireSession()
        if (!session.role.canUpload) {
            deny("uploadPhoto", "${session.role.displayName} fotoğraf yükleyemez.")
        }
        val space = spaceRepository.findSpace(spaceId)
        if (space is Event) {
            if (!space.state.canUpload()) {
                deny("uploadPhoto", "Etkinlik şu anda '${space.state.name}' durumunda; yükleme kapalı.")
            }
            if (session.role == Role.GUEST && !space.allowGuestUpload) {
                deny("uploadPhoto", "Bu etkinlikte misafir yüklemesi kapalı.")
            }
        }
        return delegate.uploadPhoto(spaceId, albumId, photo)
    }

    override suspend fun deleteMedia(spaceId: String, mediaId: String) {
        val session = requireSession()
        if (!session.role.canDelete) {
            deny("deleteMedia", "Fotoğrafı yalnızca Yönetici silebilir.")
        }
        delegate.deleteMedia(spaceId, mediaId)
    }

    override suspend fun deleteSpace(spaceId: String) {
        val session = requireSession()
        if (!session.role.canManageFolders) {
            deny("deleteSpace", "Klasörü yalnızca Yönetici silebilir.")
        }
        delegate.deleteSpace(spaceId)
    }

    override suspend fun downloadOriginal(spaceId: String, mediaId: String): ByteArray {
        requireSession()
        val space = spaceRepository.findSpace(spaceId)
        if (space is Event && !space.state.canDownload()) {
            deny("downloadOriginal", "Etkinlik '${space.state.name}' durumunda; indirme kapalı.")
        }
        return delegate.downloadOriginal(spaceId, mediaId)
    }

    override suspend fun addReaction(spaceId: String, mediaId: String, reactionCode: String): Reaction {
        requireSession()
        val space = spaceRepository.findSpace(spaceId)
        if (space is Event && !space.state.canView()) {
            deny("addReaction", "Etkinlik süresi doldu.")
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
