package com.example.ortakgaleri.data

import com.example.ortakgaleri.data.backend.MediaStorage
import com.example.ortakgaleri.data.backend.fake.FakeBackendFactory
import com.example.ortakgaleri.data.facade.TransferFacade
import com.example.ortakgaleri.data.proxy.AccessControlProxy
import com.example.ortakgaleri.data.proxy.AccessDeniedException
import com.example.ortakgaleri.data.proxy.OriginalMediaProxyManager
import com.example.ortakgaleri.data.proxy.RealGalleryActions
import com.example.ortakgaleri.data.repository.DefaultSessionManager
import com.example.ortakgaleri.data.repository.DefaultSpaceRepository
import com.example.ortakgaleri.data.upload.ExifExtractingUploader
import com.example.ortakgaleri.data.upload.RawUploader
import com.example.ortakgaleri.data.upload.RetryUploader
import com.example.ortakgaleri.data.upload.ThumbnailUploader
import com.example.ortakgaleri.domain.command.CommandQueue
import com.example.ortakgaleri.domain.log.PatternTraceRecorder
import com.example.ortakgaleri.domain.model.LocalPhoto
import com.example.ortakgaleri.domain.model.Role
import com.example.ortakgaleri.domain.model.UploadContext
import com.example.ortakgaleri.domain.model.UserSession
import com.example.ortakgaleri.domain.observer.FolderChannel
import com.example.ortakgaleri.domain.repository.MediaUploader
import com.example.ortakgaleri.domain.strategy.DuplicateNameOrSizeCheck
import com.example.ortakgaleri.domain.strategy.Temporary72hPolicy
import com.example.ortakgaleri.domain.strategy.WeightedEngagementScorer
import com.example.ortakgaleri.domain.time.MutableClock
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class DataPatternsTest {

    private val baseNow = Instant.parse("2026-12-21T12:00:00Z")

    private fun buildContext(clock: MutableClock): TestGraph {
        val trace = PatternTraceRecorder()
        val channel = FolderChannel()
        val factory = FakeBackendFactory(clock, channel, trace)
        val sessionManager = DefaultSessionManager(factory, clock, trace)
        val spaceRepo = DefaultSpaceRepository(factory, channel, clock, trace)
        val proxyManager = OriginalMediaProxyManager(factory.storage(), clock, trace)
        val uploader = RetryUploader(
            ThumbnailUploader(
                ExifExtractingUploader(RawUploader(factory.storage(), trace), trace),
                factory.storage(),
                trace
            ),
            maxRetries = 2,
            clock = clock,
            traceRecorder = trace
        )
        val real = RealGalleryActions(factory, spaceRepo, uploader, proxyManager, sessionManager, clock, trace)
        val actions = AccessControlProxy(real, sessionManager, spaceRepo, clock, trace)
        return TestGraph(factory, sessionManager, spaceRepo, proxyManager, actions, trace)
    }

    private data class TestGraph(
        val factory: FakeBackendFactory,
        val sessionManager: DefaultSessionManager,
        val spaceRepo: DefaultSpaceRepository,
        val proxyManager: OriginalMediaProxyManager,
        val actions: AccessControlProxy,
        val trace: PatternTraceRecorder
    )

    @Test
    fun `decorator pipeline executes Retry Thumbnail Exif Raw and retries transient failures`() = runTest {
        val clock = MutableClock(baseNow)
        val storage = FakeBackendFactory(clock, FolderChannel()).storage()
        var failOnce = true
        val flakyRaw = object : MediaUploader {
            val inner = RawUploader(storage)
            override suspend fun upload(photo: LocalPhoto, ctx: UploadContext) =
                if (failOnce) {
                    failOnce = false
                    throw IllegalStateException("Geçici ağ hatası")
                } else {
                    inner.upload(photo, ctx)
                }
        }
        val pipeline = RetryUploader(
            ThumbnailUploader(
                ExifExtractingUploader(flakyRaw),
                storage
            ),
            maxRetries = 2,
            clock = clock
        )

        val photo = LocalPhoto(
            id = "p1",
            fileName = "test.jpg",
            sizeBytes = 2048L,
            widthPx = 1920,
            heightPx = 1080,
            bytes = ByteArray(1024) { 7 },
            exifTags = mapOf("Kamera" to "Canon R6")
        )
        val ctx = UploadContext(
            targetSpaceId = "sp1",
            targetAlbumId = "alb1",
            uploaderId = "u1",
            policy = Temporary72hPolicy(),
            now = baseNow
        )

        val result = pipeline.upload(photo, ctx)
        assertEquals("Canon R6", result.mediaItem.exifSummary["Kamera"])
        assertTrue(result.mediaItem.thumbnailUrl.contains("thumb"))
        assertTrue(result.pipelineTrace.any { it.contains("RetryUploader: deneme #2") })
    }

    @Test
    fun `access control proxy blocks viewer upload and enforces event state`() = runTest {
        val clock = MutableClock(baseNow)
        val graph = buildContext(clock)
        val eventSpace = graph.spaceRepo.spaces.value.first { it.id == "evt-mezuniyet" }
        val photo = LocalPhoto("p1", "yeni.jpg", 1000L, 1200, 900, byteArrayOf(1, 2, 3))

        graph.sessionManager.switchRole(UserSession("u-view", "İzleyici", Role.VIEWER))
        val viewerDenied = runCatching {
            graph.actions.uploadPhoto(eventSpace.id, eventSpace.rootAlbum.id, photo)
        }.exceptionOrNull()
        assertTrue(viewerDenied is AccessDeniedException)

        graph.sessionManager.switchRole(UserSession("u-up", "Yükleyici", Role.UPLOADER))
        val uploaded = graph.actions.uploadPhoto(eventSpace.id, eventSpace.rootAlbum.id, photo)
        assertEquals("yeni.jpg", uploaded.mediaItem.name)

        // Uploader cannot delete
        val deleteDenied = runCatching {
            graph.actions.deleteMedia(eventSpace.id, uploaded.mediaItem.id)
        }.exceptionOrNull()
        assertTrue(deleteDenied is AccessDeniedException)

        // Advance time past event end -> EndedState blocks uploads
        clock.advanceBy(Duration.ofHours(20))
        graph.spaceRepo.refreshEventStates()
        val endedDenied = runCatching {
            graph.actions.uploadPhoto(eventSpace.id, eventSpace.rootAlbum.id, photo)
        }.exceptionOrNull()
        assertTrue(endedDenied is AccessDeniedException)
    }

    @Test
    fun `original media proxy lazily fetches once and serves from cache afterwards`() = runTest {
        val clock = MutableClock(baseNow)
        val graph = buildContext(clock)
        val item = graph.spaceRepo.spaces.value.first().rootAlbum.flattenMedia().first()

        val mockStorage = mockk<MediaStorage>()
        coEvery { mockStorage.getOriginal(item.originalUrl) } returns byteArrayOf(9, 8, 7)

        val proxy = OriginalMediaProxyManager(mockStorage, clock)
        assertFalse(proxy.isCached(item.id))
        assertEquals(item.thumbnailUrl, proxy.previewUrl(item))

        val firstFetch = proxy.loadOriginalBytes(item)
        val secondFetch = proxy.loadOriginalBytes(item)

        assertEquals(3, firstFetch.size)
        assertEquals(3, secondFetch.size)
        assertTrue(proxy.isCached(item.id))
        coVerify(exactly = 1) { mockStorage.getOriginal(item.originalUrl) }
    }

    @Test
    fun `transfer facade ranks top ten items using selected scorer`() = runTest {
        val clock = MutableClock(baseNow)
        val graph = buildContext(clock)
        val queue = CommandQueue(clock, scope = this)
        val facade = TransferFacade(
            galleryActions = graph.actions,
            spaceRepository = graph.spaceRepo,
            commandQueue = queue,
            qualityCheck = DuplicateNameOrSizeCheck(),
            clock = clock
        )

        val ranked = facade.rankTopTen("evt-mezuniyet", WeightedEngagementScorer())
        assertTrue(ranked.isNotEmpty())
        assertTrue(ranked.first().second >= ranked.last().second)
    }
}
