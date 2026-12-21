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
        val issues = qualityCheck.analyze(photos, existing)
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Strategy",
            component = qualityCheck::class.simpleName ?: "QualityCheck",
            detail = "Kalite kontrolü: ${photos.size} dosya, ${issues.size} uyarı"
        )
        return issues
    }

    fun enqueueUpload(
        spaceId: String,
        albumId: String,
        photo: LocalPhoto,
        delayDuration: Duration = Duration.ZERO
    ): String {
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Facade",
            component = "TransferFacade",
            detail = "Yükleme kuyruğa devredildi: ${photo.fileName}"
        )
        val cmd = UploadCommand(title = "Yükle: ${photo.fileName}") {
            galleryActions.uploadPhoto(spaceId, albumId, photo)
        }
        return commandQueue.enqueue(cmd, delayDuration)
    }

    fun enqueueDownload(spaceId: String, media: MediaItem): String {
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Facade",
            component = "TransferFacade",
            detail = "İndirme kuyruğa devredildi: ${media.name}"
        )
        val cmd = DownloadCommand(title = "Orijinal İndir: ${media.name}") {
            galleryActions.downloadOriginal(spaceId, media.id)
        }
        return commandQueue.enqueue(cmd)
    }

    fun rankTopTen(spaceId: String, scorer: EngagementScorer): List<Pair<MediaItem, Int>> {
        val media = spaceRepository.findSpace(spaceId)?.rootAlbum?.flattenMedia().orEmpty()
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Strategy",
            component = scorer::class.simpleName ?: "EngagementScorer",
            detail = "'En İyi 10' sıralandı (${scorer.displayName})"
        )
        return media
            .map { it to scorer.score(it) }
            .sortedByDescending { it.second }
            .take(10)
    }
}
