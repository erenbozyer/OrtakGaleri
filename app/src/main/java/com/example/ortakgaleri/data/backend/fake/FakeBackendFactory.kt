package com.example.ortakgaleri.data.backend.fake

import com.example.ortakgaleri.data.backend.AuthService
import com.example.ortakgaleri.data.backend.BackendFactory
import com.example.ortakgaleri.data.backend.MediaStorage
import com.example.ortakgaleri.data.backend.RealtimeChannel
import com.example.ortakgaleri.data.backend.RemoteDataSource
import com.example.ortakgaleri.domain.factory.SpaceFactory
import com.example.ortakgaleri.domain.log.PatternTraceRecorder
import com.example.ortakgaleri.domain.model.Album
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.Reaction
import com.example.ortakgaleri.domain.model.ReactionFlyweightFactory
import com.example.ortakgaleri.domain.model.Role
import com.example.ortakgaleri.domain.model.Space
import com.example.ortakgaleri.domain.model.UserSession
import com.example.ortakgaleri.domain.observer.FolderChannel
import com.example.ortakgaleri.domain.observer.GalleryDomainEvent
import com.example.ortakgaleri.domain.strategy.PermanentArchivePolicy
import com.example.ortakgaleri.domain.strategy.Temporary72hPolicy
import com.example.ortakgaleri.domain.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class FakeAuthService(
    initialSession: UserSession = UserSession("user-admin", "Ahmet (Yönetici)", Role.ADMIN)
) : AuthService {
    @Volatile
    private var current: UserSession = initialSession

    override suspend fun signInAnonymously(displayName: String): UserSession {
        val guest = UserSession(
            userId = "guest-${UUID.randomUUID().toString().take(5)}",
            displayName = displayName.ifBlank { "Misafir" },
            role = Role.GUEST
        )
        current = guest
        return guest
    }

    override fun currentUser(): UserSession = current

    override fun switchUser(session: UserSession) {
        current = session
    }
}

class FakeMediaStorage : MediaStorage {
    private val store = ConcurrentHashMap<String, ByteArray>()

    fun seed(url: String, bytes: ByteArray) {
        store[url] = bytes
    }

    override suspend fun putOriginal(bucket: String, key: String, bytes: ByteArray): String {
        val url = "fake://$bucket/orig/$key"
        store[url] = bytes
        return url
    }

    override suspend fun putThumbnail(bucket: String, key: String, bytes: ByteArray): String {
        val url = "fake://$bucket/thumb/$key"
        store[url] = bytes
        return url
    }

    override suspend fun getOriginal(originalUrl: String): ByteArray {
        delay(120) // Simulates fetching full-res asset only when requested by Proxy
        return store[originalUrl] ?: "FAKE_ORIGINAL_IMAGE_BYTES:$originalUrl".encodeToByteArray()
    }

    override suspend fun delete(url: String) {
        store.remove(url)
    }
}

class FakeRealtimeChannel(
    private val folderChannel: FolderChannel
) : RealtimeChannel {
    override fun events(): Flow<GalleryDomainEvent> = folderChannel.events

    override fun broadcast(event: GalleryDomainEvent) {
        folderChannel.publish(event)
    }
}

class FakeRemoteDataSource(
    private val clock: Clock,
    private val storage: FakeMediaStorage
) : RemoteDataSource {
    private val spaces = linkedMapOf<String, Space>()

    init {
        seedDemoData()
    }

    private fun seedDemoData() {
        val now = clock.now()

        val kapadokya = SpaceFactory.createFolder(
            name = "Kapadokya Gezisi",
            createdBy = "user-admin",
            joinCode = "102030",
            policy = PermanentArchivePolicy()
        )
        val balonlar = Album(id = "alb-balonlar", name = "Sabah Balonları", parentId = kapadokya.rootAlbum.id)
        val yemek = Album(id = "alb-aksam", name = "Akşam Yemeği", parentId = kapadokya.rootAlbum.id)

        val item1 = MediaItem(
            id = "med-101",
            name = "IMG_kapadokya_sunrise.jpg",
            sizeBytes = 4_250_000L,
            thumbnailUrl = "fake://archive-permanent/thumb/med-101",
            originalUrl = "fake://archive-permanent/orig/med-101",
            uploaderId = "user-admin",
            capturedAt = now.minus(Duration.ofHours(6)),
            uploadedAt = now.minus(Duration.ofHours(5)),
            expiresAt = null,
            exifSummary = mapOf("Kamera" to "Pixel 9 Pro", "ISO" to "100", "Çözünürlük" to "4080x3072"),
            downloadCount = 4,
            reactions = listOf(
                Reaction("user-2", ReactionFlyweightFactory.get("fire"), now),
                Reaction("user-3", ReactionFlyweightFactory.get("heart"), now)
            ),
            widthPx = 4080,
            heightPx = 3072,
            colorSeed = 1
        )
        val item2 = MediaItem(
            id = "med-102",
            name = "IMG_vadi_yuruyusu.jpg",
            sizeBytes = 3_180_000L,
            thumbnailUrl = "fake://archive-permanent/thumb/med-102",
            originalUrl = "fake://archive-permanent/orig/med-102",
            uploaderId = "user-uploader",
            capturedAt = now.minus(Duration.ofHours(4)),
            uploadedAt = now.minus(Duration.ofHours(3)),
            expiresAt = null,
            exifSummary = mapOf("Kamera" to "iPhone 15", "ISO" to "200", "Çözünürlük" to "4032x3024"),
            downloadCount = 2,
            reactions = listOf(Reaction("user-admin", ReactionFlyweightFactory.get("clap"), now)),
            widthPx = 4032,
            heightPx = 3024,
            colorSeed = 2
        )
        val item3 = MediaItem(
            id = "med-103",
            name = "IMG_peri_bacalari.jpg",
            sizeBytes = 5_100_000L,
            thumbnailUrl = "fake://archive-permanent/thumb/med-103",
            originalUrl = "fake://archive-permanent/orig/med-103",
            uploaderId = "user-admin",
            capturedAt = now.minus(Duration.ofHours(3)),
            uploadedAt = now.minus(Duration.ofHours(2)),
            expiresAt = null,
            exifSummary = mapOf("Kamera" to "Sony A7 IV", "ISO" to "400", "Çözünürlük" to "6000x4000"),
            downloadCount = 6,
            reactions = listOf(
                Reaction("user-2", ReactionFlyweightFactory.get("heart"), now),
                Reaction("user-3", ReactionFlyweightFactory.get("fire"), now),
                Reaction("user-4", ReactionFlyweightFactory.get("clap"), now)
            ),
            widthPx = 6000,
            heightPx = 4000,
            colorSeed = 3
        )

        balonlar.add(item1)
        balonlar.add(item2)
        kapadokya.rootAlbum.add(balonlar)
        kapadokya.rootAlbum.add(yemek)
        kapadokya.rootAlbum.add(item3)

        storage.seed(item1.originalUrl, ByteArray(1024) { 1 })
        storage.seed(item2.originalUrl, ByteArray(1024) { 2 })
        storage.seed(item3.originalUrl, ByteArray(1024) { 3 })

        val mezuniyet = SpaceFactory.createEvent {
            id("evt-mezuniyet")
            name("Mezuniyet 2026")
            joinCode("202601")
            createdBy("user-admin")
            startsAt(now.minus(Duration.ofHours(1)))
            endsAt(now.plus(Duration.ofHours(12)))
            evaluationTime(now)
            storagePolicy(Temporary72hPolicy())
        }
        val eventPhoto = MediaItem(
            id = "med-201",
            name = "IMG_kep_atma.jpg",
            sizeBytes = 3_900_000L,
            thumbnailUrl = "fake://temp-72h/thumb/med-201",
            originalUrl = "fake://temp-72h/orig/med-201",
            uploaderId = "guest-01",
            capturedAt = now.minus(Duration.ofMinutes(20)),
            uploadedAt = now.minus(Duration.ofMinutes(15)),
            expiresAt = now.plus(Duration.ofHours(72)),
            exifSummary = mapOf("Kamera" to "Galaxy S24", "ISO" to "320", "Çözünürlük" to "4000x3000"),
            downloadCount = 5,
            reactions = listOf(Reaction("user-admin", ReactionFlyweightFactory.get("fire"), now)),
            widthPx = 4000,
            heightPx = 3000,
            colorSeed = 4
        )
        mezuniyet.rootAlbum.add(eventPhoto)
        storage.seed(eventPhoto.originalUrl, ByteArray(1024) { 4 })

        spaces[kapadokya.id] = kapadokya
        spaces[mezuniyet.id] = mezuniyet
    }

    override fun loadInitialSpaces(): List<Space> = spaces.values.toList()

    override fun upsertSpace(space: Space) {
        spaces[space.id] = space
    }

    override fun appendMedia(spaceId: String, albumId: String, item: MediaItem) {
        val space = spaces[spaceId] ?: return
        space.rootAlbum.findAlbum(albumId)?.add(item)
    }
}

/**
 * Concrete Abstract Factory for offline / in-memory demonstration & deterministic tests.
 */
class FakeBackendFactory(
    clock: Clock,
    folderChannel: FolderChannel,
    private val traceRecorder: PatternTraceRecorder? = null
) : BackendFactory {
    override val providerName: String = "FakeBackendFactory (Bellek İçi)"

    private val authService = FakeAuthService()
    private val mediaStorage = FakeMediaStorage()
    private val realtimeChannel = FakeRealtimeChannel(folderChannel)
    private val remoteDataSource = FakeRemoteDataSource(clock, mediaStorage)

    override fun auth(): AuthService {
        return authService
    }

    override fun storage(): MediaStorage {
        return mediaStorage
    }

    override fun realtime(): RealtimeChannel {
        return realtimeChannel
    }

    override fun remote(): RemoteDataSource {
        return remoteDataSource
    }
}
