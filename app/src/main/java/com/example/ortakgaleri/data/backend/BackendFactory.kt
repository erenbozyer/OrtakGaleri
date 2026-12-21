package com.example.ortakgaleri.data.backend

import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.Space
import com.example.ortakgaleri.domain.model.UserSession
import com.example.ortakgaleri.domain.observer.GalleryDomainEvent
import kotlinx.coroutines.flow.Flow

interface AuthService {
    suspend fun signInAnonymously(displayName: String): UserSession
    fun currentUser(): UserSession
    fun switchUser(session: UserSession)
}

interface MediaStorage {
    suspend fun putOriginal(bucket: String, key: String, bytes: ByteArray): String
    suspend fun putThumbnail(bucket: String, key: String, bytes: ByteArray): String
    suspend fun getOriginal(originalUrl: String): ByteArray
    suspend fun delete(url: String)
}

interface RealtimeChannel {
    fun events(): Flow<GalleryDomainEvent>
    fun broadcast(event: GalleryDomainEvent)
}

interface RemoteDataSource {
    fun loadInitialSpaces(): List<Space>
    fun upsertSpace(space: Space)
    fun appendMedia(spaceId: String, albumId: String, item: MediaItem)
}

/**
 * Abstract Factory pattern: Provides a consistent family of backend services (Fake or Supabase).
 */
interface BackendFactory {
    val providerName: String
    fun auth(): AuthService
    fun storage(): MediaStorage
    fun realtime(): RealtimeChannel
    fun remote(): RemoteDataSource
}
