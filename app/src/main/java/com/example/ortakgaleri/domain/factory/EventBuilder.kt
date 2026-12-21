package com.example.ortakgaleri.domain.factory

import com.example.ortakgaleri.domain.model.Album
import com.example.ortakgaleri.domain.model.Event
import com.example.ortakgaleri.domain.model.Folder
import com.example.ortakgaleri.domain.state.ScheduledState
import com.example.ortakgaleri.domain.strategy.PermanentArchivePolicy
import com.example.ortakgaleri.domain.strategy.StoragePolicy
import com.example.ortakgaleri.domain.strategy.Temporary72hPolicy
import java.time.Instant
import java.util.UUID

/**
 * Builder pattern: Validates multi-parameter Event configuration before creation.
 */
class EventBuilder {
    private var id: String = "evt-" + UUID.randomUUID().toString().take(8)
    private var name: String = ""
    private var joinCode: String = (100000..999999).random().toString()
    private var createdBy: String = "user-admin"
    private var startsAt: Instant = Instant.now()
    private var endsAt: Instant = Instant.now().plusSeconds(3600 * 4)
    private var storagePolicy: StoragePolicy = Temporary72hPolicy()
    private var allowGuestUpload: Boolean = true
    private var now: Instant = startsAt

    fun id(value: String) = apply { id = value }
    fun name(value: String) = apply { name = value }
    fun joinCode(value: String) = apply { joinCode = value }
    fun createdBy(value: String) = apply { createdBy = value }
    fun startsAt(value: Instant) = apply { startsAt = value }
    fun endsAt(value: Instant) = apply { endsAt = value }
    fun storagePolicy(value: StoragePolicy) = apply { storagePolicy = value }
    fun allowGuestUpload(value: Boolean) = apply { allowGuestUpload = value }
    fun evaluationTime(value: Instant) = apply { now = value }

    fun build(): Event {
        require(name.isNotBlank()) { "Etkinlik adı boş olamaz." }
        require(joinCode.length == 6 && joinCode.all { it.isDigit() }) {
            "Katılım kodu 6 haneli sayı olmalıdır."
        }
        require(endsAt.isAfter(startsAt)) { "Bitiş zamanı başlangıçtan sonra olmalıdır." }

        val initialState = ScheduledState.next(now = now, startsAt = startsAt, endsAt = endsAt)
        return Event(
            id = id,
            name = name.trim(),
            joinCode = joinCode,
            rootAlbum = Album(id = "album-$id", name = name.trim()),
            createdBy = createdBy,
            storagePolicy = storagePolicy,
            startsAt = startsAt,
            endsAt = endsAt,
            state = initialState,
            allowGuestUpload = allowGuestUpload
        )
    }
}

/**
 * Factory Method pattern: Creates Folder or Event spaces uniformly.
 */
object SpaceFactory {
    fun createFolder(
        name: String,
        createdBy: String,
        joinCode: String = (100000..999999).random().toString(),
        policy: StoragePolicy = PermanentArchivePolicy()
    ): Folder {
        require(name.isNotBlank()) { "Klasör adı boş olamaz." }
        val id = "fld-" + UUID.randomUUID().toString().take(8)
        return Folder(
            id = id,
            name = name.trim(),
            joinCode = joinCode,
            rootAlbum = Album(id = "album-$id", name = name.trim()),
            createdBy = createdBy,
            storagePolicy = policy
        )
    }

    fun createEvent(configure: EventBuilder.() -> Unit): Event =
        EventBuilder().apply(configure).build()
}
