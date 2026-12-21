package com.example.ortakgaleri.data.facade

import com.example.ortakgaleri.domain.command.CommandQueue
import com.example.ortakgaleri.domain.command.DownloadCommand
import com.example.ortakgaleri.domain.command.UploadCommand
import com.example.ortakgaleri.domain.log.PatternTraceRecorder
import com.example.ortakgaleri.domain.model.LocalPhoto
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.QualityIssue
import com.example.ortakgaleri.domain.repository.GalleryActions
import com.example.ortakgaleri.domain.repository.SpaceRepository
import com.example.ortakgaleri.domain.strategy.EngagementScorer
import com.example.ortakgaleri.domain.strategy.QualityCheck
import com.example.ortakgaleri.domain.time.Clock
import java.time.Duration

/**
 * Facade pattern: Provides a unified, simplified API for UI/ViewModels by coordinating
 * QualityCheck (Strategy), AccessControlProxy (Proxy), Decorator upload chain, and CommandQueue (Command).
 */
class TransferFacade(
    private val galleryActions: GalleryActions,
    private val spaceRepository: SpaceRepository,
    private val commandQueue: CommandQueue,
    private val qualityCheck: QualityCheck,
    private val clock: Clock,
    private val traceRecorder: PatternTraceRecorder? = null
) {
    fun checkQuality(spaceId: String, photos: List<LocalPhoto>): List<QualityIssue> {
        val existing = spaceRepository.findSpace(spaceId)?.rootAlbum?.flattenMedia().orEmpty()
        return qualityCheck.analyze(photos, existing)
    }

    fun enqueueUpload(
        spaceId: String,
        albumId: String,
        photo: LocalPhoto,
        delayDuration: Duration = Duration.ZERO
    ): String {
        val cmd = UploadCommand(title = "Yükle: ${photo.fileName}") {
            galleryActions.uploadPhoto(spaceId, albumId, photo)
        }
        return commandQueue.enqueue(cmd, delayDuration)
    }

    fun enqueueDownload(
        spaceId: String,
        media: MediaItem,
        onBytesReady: suspend (MediaItem, ByteArray) -> Unit = { _, _ -> }
    ): String {
        val cmd = DownloadCommand(title = "İndir: ${media.name}") {
            val bytes = galleryActions.downloadOriginal(spaceId, media.id)
            onBytesReady(media, bytes)
        }
        return commandQueue.enqueue(cmd)
    }

    /**
     * Batch-downloads every photo in a Space (including nested sub-albums via Composite.flattenMedia).
     */
    fun enqueueDownloadAllInSpace(
        spaceId: String,
        onEachSaved: suspend (MediaItem, ByteArray) -> Unit = { _, _ -> }
    ): List<String> {
        val space = spaceRepository.findSpace(spaceId) ?: return emptyList()
        val allMedia = space.rootAlbum.flattenMedia()
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Facade + Composite + Command",
            component = "TransferFacade",
            detail = "${space.name} içindeki ${allMedia.size} fotoğraf toplu indirme kuyruğuna alındı"
        )
        return allMedia.map { media ->
            enqueueDownload(spaceId, media, onEachSaved)
        }
    }

    fun rankTopTen(spaceId: String, scorer: EngagementScorer): List<Pair<MediaItem, Int>> {
        val media = spaceRepository.findSpace(spaceId)?.rootAlbum?.flattenMedia().orEmpty()
        return media
            .map { it to scorer.score(it) }
            .sortedByDescending { it.second }
            .take(10)
    }
}
