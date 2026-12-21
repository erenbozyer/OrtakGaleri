package com.example.ortakgaleri.domain

import com.example.ortakgaleri.domain.command.CommandQueue
import com.example.ortakgaleri.domain.command.CommandStatus
import com.example.ortakgaleri.domain.command.DownloadCommand
import com.example.ortakgaleri.domain.factory.EventBuilder
import com.example.ortakgaleri.domain.factory.SpaceFactory
import com.example.ortakgaleri.domain.model.Album
import com.example.ortakgaleri.domain.model.LocalPhoto
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.Reaction
import com.example.ortakgaleri.domain.model.ReactionFlyweightFactory
import com.example.ortakgaleri.domain.observer.FolderChannel
import com.example.ortakgaleri.domain.observer.FolderObserver
import com.example.ortakgaleri.domain.observer.GalleryDomainEvent
import com.example.ortakgaleri.domain.state.ActiveState
import com.example.ortakgaleri.domain.state.EndedState
import com.example.ortakgaleri.domain.state.ExpiredState
import com.example.ortakgaleri.domain.state.ScheduledState
import com.example.ortakgaleri.domain.strategy.CompositeQualityCheck
import com.example.ortakgaleri.domain.strategy.DuplicateNameOrSizeCheck
import com.example.ortakgaleri.domain.strategy.MinResolutionCheck
import com.example.ortakgaleri.domain.strategy.PermanentArchivePolicy
import com.example.ortakgaleri.domain.strategy.ReactionFirstScorer
import com.example.ortakgaleri.domain.strategy.Temporary72hPolicy
import com.example.ortakgaleri.domain.strategy.WeightedEngagementScorer
import com.example.ortakgaleri.domain.time.MutableClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class DomainPatternsTest {

    private val baseNow = Instant.parse("2026-12-21T12:00:00Z")

    private fun sampleMedia(
        id: String,
        name: String = "$id.jpg",
        sizeBytes: Long = 1_000L,
        downloads: Int = 0,
        reactionCount: Int = 0
    ): MediaItem {
        val reactionType = ReactionFlyweightFactory.get("heart")
        val reactions = List(reactionCount) { Reaction("u-$it", reactionType, baseNow) }
        return MediaItem(
            id = id,
            name = name,
            sizeBytes = sizeBytes,
            thumbnailUrl = "fake://thumb/$id",
            originalUrl = "fake://orig/$id",
            uploaderId = "u1",
            capturedAt = baseNow,
            uploadedAt = baseNow,
            downloadCount = downloads,
            reactions = reactions
        )
    }

    @Test
    fun `composite album calculates recursive mediaCount and totalSizeBytes`() {
        val root = Album("root", "Gezi")
        val sub = Album("sub", "Balonlar", parentId = "root")
        sub.add(sampleMedia("m1", sizeBytes = 2000L))
        sub.add(sampleMedia("m2", sizeBytes = 3000L))
        root.add(sub)
        root.add(sampleMedia("m3", sizeBytes = 5000L))

        assertEquals(3, root.mediaCount())
        assertEquals(10_000L, root.totalSizeBytes())
        assertEquals(2, sub.mediaCount())
        assertEquals(3, root.flattenMedia().size)
    }

    @Test
    fun `state pattern transitions across Scheduled Active Ended Expired via Clock`() {
        val clock = MutableClock(baseNow)
        val startsAt = baseNow.plus(Duration.ofHours(2))
        val endsAt = baseNow.plus(Duration.ofHours(6))

        var state = ScheduledState.next(clock.now(), startsAt, endsAt)
        assertEquals(ScheduledState, state)
        assertFalse(state.canUpload())
        assertFalse(state.canDownload())

        clock.advanceBy(Duration.ofHours(3))
        state = state.next(clock.now(), startsAt, endsAt)
        assertEquals(ActiveState, state)
        assertTrue(state.canUpload())
        assertTrue(state.canDownload())

        clock.advanceBy(Duration.ofHours(4))
        state = state.next(clock.now(), startsAt, endsAt)
        assertEquals(EndedState, state)
        assertFalse(state.canUpload())
        assertTrue(state.canDownload())

        clock.advanceBy(Duration.ofHours(73))
        state = state.next(clock.now(), startsAt, endsAt)
        assertEquals(ExpiredState, state)
        assertFalse(state.canUpload())
        assertFalse(state.canDownload())
        assertFalse(state.canView())
    }

    @Test
    fun `strategy storage policies compute expected expiration`() {
        val temp = Temporary72hPolicy()
        val perm = PermanentArchivePolicy()

        assertEquals(baseNow.plus(Duration.ofHours(72)), temp.expiresAt(baseNow))
        assertNull(perm.expiresAt(baseNow))
    }

    @Test
    fun `strategy quality check detects duplicate and low resolution photos`() {
        val existing = listOf(sampleMedia("m1", name = "dup.jpg", sizeBytes = 5000L))
        val batch = listOf(
            LocalPhoto("p1", "dup.jpg", 5000L, 1920, 1080, byteArrayOf(1)),
            LocalPhoto("p2", "tiny.jpg", 1000L, 320, 240, byteArrayOf(2)),
            LocalPhoto("p3", "good.jpg", 8000L, 1920, 1080, byteArrayOf(3))
        )

        val check = CompositeQualityCheck(listOf(DuplicateNameOrSizeCheck(), MinResolutionCheck()))
        val issues = check.analyze(batch, existing)

        assertEquals(2, issues.size)
        assertTrue(issues.any { it.photoId == "p1" })
        assertTrue(issues.any { it.photoId == "p2" })
    }

    @Test
    fun `strategy engagement scorers produce different rankings`() {
        val downloadedItem = sampleMedia("m-dl", downloads = 4, reactionCount = 1)
        val reactedItem = sampleMedia("m-react", downloads = 1, reactionCount = 5)

        val weighted = WeightedEngagementScorer()
        val reactionFirst = ReactionFirstScorer()

        assertTrue(weighted.score(downloadedItem) > weighted.score(reactedItem))
        assertTrue(reactionFirst.score(reactedItem) > reactionFirst.score(downloadedItem))
    }

    @Test
    fun `builder validates event time bounds and factory creates spaces`() {
        assertThrows(IllegalArgumentException::class.java) {
            EventBuilder()
                .name("Hatalı Etkinlik")
                .startsAt(baseNow)
                .endsAt(baseNow.minusSeconds(60))
                .build()
        }

        val folder = SpaceFactory.createFolder(name = "Yaz Tatili", createdBy = "u1")
        assertEquals("Yaz Tatili", folder.name)
        assertEquals(6, folder.joinCode.length)
    }

    @Test
    fun `observer folder channel notifies subscribers and supports unsubscribe`() {
        val channel = FolderChannel()
        val received = mutableListOf<GalleryDomainEvent>()
        val observer = FolderObserver { received += it }

        channel.subscribe(observer)
        channel.publish(GalleryDomainEvent.AlbumCreated("sp1", "alb0", "alb1", "Deniz"))
        assertEquals(1, received.size)

        channel.unsubscribe(observer)
        channel.publish(GalleryDomainEvent.MediaDeleted("sp1", "m1"))
        assertEquals(1, received.size)
    }

    @Test
    fun `flyweight factory returns shared ReactionType instances`() {
        val first = ReactionFlyweightFactory.get("fire")
        val second = ReactionFlyweightFactory.get("FIRE")
        assertSame(first, second)
    }

    @Test
    fun `command queue executes and cancels commands`() = runTest {
        val clock = MutableClock(baseNow)
        val queue = CommandQueue(clock = clock, scope = this)

        var executed = false
        val runId = queue.enqueue(DownloadCommand(title = "İndir 1") { executed = true })
        advanceUntilIdle()
        assertTrue(executed)
        assertEquals(CommandStatus.SUCCEEDED, queue.entries.value.first { it.id == runId }.status)

        var delayedRan = false
        val cancelId = queue.enqueue(
            DownloadCommand(title = "Gecikmeli") {
                delay(5_000)
                delayedRan = true
            },
            delayDuration = Duration.ofSeconds(10)
        )
        queue.cancel(cancelId)
        advanceUntilIdle()
        assertFalse(delayedRan)
        assertEquals(CommandStatus.CANCELLED, queue.entries.value.first { it.id == cancelId }.status)
    }
}
