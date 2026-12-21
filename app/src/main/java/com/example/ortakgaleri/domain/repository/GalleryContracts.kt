package com.example.ortakgaleri.domain.repository

import com.example.ortakgaleri.domain.model.Album
import com.example.ortakgaleri.domain.model.LocalPhoto
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.Reaction
import com.example.ortakgaleri.domain.model.Space
import com.example.ortakgaleri.domain.model.UploadContext
import com.example.ortakgaleri.domain.model.UploadResult
import com.example.ortakgaleri.domain.model.UserSession
import kotlinx.coroutines.flow.StateFlow

/**
 * Decorator pattern base component for upload processing stages.
 */
interface MediaUploader {
    suspend fun upload(photo: LocalPhoto, ctx: UploadContext): UploadResult
}

/**
 * Subject interface protected by AccessControlProxy (Proxy pattern).
 */
interface GalleryActions {
    suspend fun createSubAlbum(spaceId: String, parentAlbumId: String, name: String): Album
    suspend fun uploadPhoto(spaceId: String, albumId: String, photo: LocalPhoto): UploadResult
    suspend fun deleteMedia(spaceId: String, mediaId: String)
    suspend fun deleteSpace(spaceId: String)
    suspend fun downloadOriginal(spaceId: String, mediaId: String): ByteArray
    suspend fun addReaction(spaceId: String, mediaId: String, reactionCode: String): Reaction
}

interface SessionManager {
    val currentSession: StateFlow<UserSession?>
    fun login(session: UserSession)
    fun logout()
}

interface SpaceRepository {
    val spaces: StateFlow<List<Space>>
    fun findSpace(spaceId: String): Space?
    fun findByJoinCode(code: String): Space?
    fun saveSpace(space: Space)
    fun deleteSpace(spaceId: String)
    fun notifySpaceMutated(spaceId: String) {}
    suspend fun syncFromRemote() {}
    fun refreshEventStates()
    fun updateMedia(spaceId: String, updated: MediaItem)
}
