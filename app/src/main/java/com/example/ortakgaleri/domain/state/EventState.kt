package com.example.ortakgaleri.domain.state

import java.time.Duration
import java.time.Instant

/**
 * State pattern: Encapsulates event lifecycle behavior without scattered if/when branches.
 */
sealed interface EventState {
    val name: String
    val description: String

    fun canUpload(): Boolean
    fun canDownload(): Boolean
    fun canView(): Boolean

    fun next(
        now: Instant,
        startsAt: Instant,
        endsAt: Instant,
        retentionDuration: Duration = Duration.ofHours(72)
    ): EventState
}

data object ScheduledState : EventState {
    override val name: String = "Scheduled"
    override val description: String = "Etkinlik henüz başlamadı; yükleme ve indirme kapalı."

    override fun canUpload(): Boolean = false
    override fun canDownload(): Boolean = false
    override fun canView(): Boolean = true

    override fun next(
        now: Instant,
        startsAt: Instant,
        endsAt: Instant,
        retentionDuration: Duration
    ): EventState = when {
        now.isBefore(startsAt) -> ScheduledState
        now.isBefore(endsAt) -> ActiveState
        now.isBefore(endsAt.plus(retentionDuration)) -> EndedState
        else -> ExpiredState
    }
}

data object ActiveState : EventState {
    override val name: String = "Active"
    override val description: String = "Etkinlik aktif; fotoğraf yükleme ve indirme açık."

    override fun canUpload(): Boolean = true
    override fun canDownload(): Boolean = true
    override fun canView(): Boolean = true

    override fun next(
        now: Instant,
        startsAt: Instant,
        endsAt: Instant,
        retentionDuration: Duration
    ): EventState = when {
        now.isBefore(startsAt) -> ScheduledState
        now.isBefore(endsAt) -> ActiveState
        now.isBefore(endsAt.plus(retentionDuration)) -> EndedState
        else -> ExpiredState
    }
}

data object EndedState : EventState {
    override val name: String = "Ended"
    override val description: String = "Etkinlik sona erdi; yalnızca indirme açık (72s bekleme)."

    override fun canUpload(): Boolean = false
    override fun canDownload(): Boolean = true
    override fun canView(): Boolean = true

    override fun next(
        now: Instant,
        startsAt: Instant,
        endsAt: Instant,
        retentionDuration: Duration
    ): EventState = when {
        now.isBefore(startsAt) -> ScheduledState
        now.isBefore(endsAt) -> ActiveState
        now.isBefore(endsAt.plus(retentionDuration)) -> EndedState
        else -> ExpiredState
    }
}

data object ExpiredState : EventState {
    override val name: String = "Expired"
    override val description: String = "Süre doldu; medya erişimi kapatıldı ve temizlendi."

    override fun canUpload(): Boolean = false
    override fun canDownload(): Boolean = false
    override fun canView(): Boolean = false

    override fun next(
        now: Instant,
        startsAt: Instant,
        endsAt: Instant,
        retentionDuration: Duration
    ): EventState = when {
        now.isBefore(startsAt) -> ScheduledState
        now.isBefore(endsAt) -> ActiveState
        now.isBefore(endsAt.plus(retentionDuration)) -> EndedState
        else -> ExpiredState
    }
}
