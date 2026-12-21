package com.example.ortakgaleri.domain.model

import com.example.ortakgaleri.domain.state.EventState
import com.example.ortakgaleri.domain.strategy.StoragePolicy
import java.time.Instant

sealed interface Space {
    val id: String
    val name: String
    val joinCode: String
    val rootAlbum: Album
    val createdBy: String
    val storagePolicy: StoragePolicy
}

data class Folder(
    override val id: String,
    override val name: String,
    override val joinCode: String,
    override val rootAlbum: Album,
    override val createdBy: String,
    override val storagePolicy: StoragePolicy
) : Space

data class Event(
    override val id: String,
    override val name: String,
    override val joinCode: String,
    override val rootAlbum: Album,
    override val createdBy: String,
    override val storagePolicy: StoragePolicy,
    val startsAt: Instant,
    val endsAt: Instant,
    val state: EventState,
    val allowGuestUpload: Boolean = true
) : Space
