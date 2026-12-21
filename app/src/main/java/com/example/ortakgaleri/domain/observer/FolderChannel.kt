package com.example.ortakgaleri.domain.observer

import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.Reaction
import com.example.ortakgaleri.domain.state.EventState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface GalleryDomainEvent {
    val spaceId: String

    data class MediaAdded(
        override val spaceId: String,
        val albumId: String,
        val mediaItem: MediaItem
    ) : GalleryDomainEvent

    data class AlbumCreated(
        override val spaceId: String,
        val parentAlbumId: String,
        val newAlbumId: String,
        val name: String
    ) : GalleryDomainEvent

    data class ReactionAdded(
        override val spaceId: String,
        val mediaId: String,
        val reaction: Reaction
    ) : GalleryDomainEvent

    data class MediaDeleted(
        override val spaceId: String,
        val mediaId: String
    ) : GalleryDomainEvent

    data class EventStateChanged(
        override val spaceId: String,
        val previousState: EventState,
        val newState: EventState
    ) : GalleryDomainEvent
}

fun interface FolderObserver {
    fun onEvent(event: GalleryDomainEvent)
}

/**
 * Observer pattern (Subject): Broadcasts gallery changes to subscribed observers & UI streams.
 */
class FolderChannel {
    private val observers = linkedSetOf<FolderObserver>()
    private val _events = MutableSharedFlow<GalleryDomainEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<GalleryDomainEvent> = _events.asSharedFlow()

    fun subscribe(observer: FolderObserver) {
        observers += observer
    }

    fun unsubscribe(observer: FolderObserver) {
        observers -= observer
    }

    fun observerCount(): Int = observers.size

    fun publish(event: GalleryDomainEvent) {
        observers.toList().forEach { it.onEvent(event) }
        _events.tryEmit(event)
    }
}
