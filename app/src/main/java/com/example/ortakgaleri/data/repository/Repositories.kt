package com.example.ortakgaleri.data.repository

import com.example.ortakgaleri.data.backend.BackendFactory
import com.example.ortakgaleri.domain.log.PatternTraceRecorder
import com.example.ortakgaleri.domain.model.Event
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.Space
import com.example.ortakgaleri.domain.model.UserSession
import com.example.ortakgaleri.domain.observer.FolderChannel
import com.example.ortakgaleri.domain.observer.GalleryDomainEvent
import com.example.ortakgaleri.domain.repository.SessionManager
import com.example.ortakgaleri.domain.repository.SpaceRepository
import com.example.ortakgaleri.domain.state.ExpiredState
import com.example.ortakgaleri.domain.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class DefaultSessionManager(
    private val backendFactory: BackendFactory,
    private val clock: Clock,
    private val traceRecorder: PatternTraceRecorder? = null
) : SessionManager {
    private val _currentSession = MutableStateFlow<UserSession?>(null)
    override val currentSession: StateFlow<UserSession?> = _currentSession.asStateFlow()

    override fun login(session: UserSession) {
        backendFactory.auth().switchUser(session)
        _currentSession.value = session
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Proxy / Session",
            component = "DefaultSessionManager",
            detail = "Giriş yapıldı: ${session.displayName} (${session.role.displayName})"
        )
    }

    override fun logout() {
        _currentSession.value = null
    }
}

class DefaultSpaceRepository(
    private val backendFactory: BackendFactory,
    private val folderChannel: FolderChannel,
    private val clock: Clock,
    private val traceRecorder: PatternTraceRecorder? = null,
    loadSynchronously: Boolean = true
) : SpaceRepository {

    private val _spaces = MutableStateFlow(
        if (loadSynchronously) backendFactory.remote().loadInitialSpaces() else emptyList()
    )
    override val spaces: StateFlow<List<Space>> = _spaces.asStateFlow()

    override suspend fun syncFromRemote() {
        val loaded = withContext(Dispatchers.IO) {
            backendFactory.remote().loadInitialSpaces()
        }
        _spaces.value = loaded
    }

    override fun findSpace(spaceId: String): Space? =
        _spaces.value.firstOrNull { it.id == spaceId }

    override fun findByJoinCode(code: String): Space? =
        _spaces.value.firstOrNull { it.joinCode == code.trim() }

    override fun saveSpace(space: Space) {
        backendFactory.remote().upsertSpace(space)
        val list = _spaces.value.toMutableList()
        val idx = list.indexOfFirst { it.id == space.id }
        if (idx >= 0) {
            list[idx] = space
        } else {
            list.add(0, space)
        }
        _spaces.value = list
    }

    override fun deleteSpace(spaceId: String) {
        backendFactory.remote().deleteSpace(spaceId)
        _spaces.value = _spaces.value.filterNot { it.id == spaceId }
    }

    override fun notifySpaceMutated(spaceId: String) {
        _spaces.value = _spaces.value.map { space ->
            if (space.id == spaceId) {
                when (space) {
                    is com.example.ortakgaleri.domain.model.Folder ->
                        space.copy(rootAlbum = space.rootAlbum.copyTree())
                    is Event ->
                        space.copy(rootAlbum = space.rootAlbum.copyTree())
                }
            } else {
                space
            }
        }
    }

    override fun refreshEventStates() {
        val now = clock.now()
        var changed = false
        val updated = _spaces.value.map { space ->
            if (space is Event) {
                val nextState = space.state.next(
                    now = now,
                    startsAt = space.startsAt,
                    endsAt = space.endsAt
                )
                if (nextState != space.state) {
                    changed = true
                    if (nextState == ExpiredState) {
                        space.rootAlbum.flattenMedia().forEach { media ->
                            space.rootAlbum.remove(media.id)
                        }
                    }
                    traceRecorder?.record(
                        timestamp = now,
                        patternName = "State",
                        component = nextState::class.simpleName ?: "EventState",
                        detail = "${space.name}: ${space.state.name} -> ${nextState.name}"
                    )
                    folderChannel.publish(
                        GalleryDomainEvent.EventStateChanged(
                            spaceId = space.id,
                            previousState = space.state,
                            newState = nextState
                        )
                    )
                    val newEvent = space.copy(state = nextState)
                    backendFactory.remote().upsertSpace(newEvent)
                    newEvent
                } else {
                    space
                }
            } else {
                space
            }
        }
        if (changed) {
            _spaces.value = updated
        }
    }

    override fun updateMedia(spaceId: String, updated: MediaItem) {
        val current = _spaces.value.toMutableList()
        val idx = current.indexOfFirst { it.id == spaceId }
        if (idx >= 0) {
            val space = current[idx]
            space.rootAlbum.replaceMedia(updated)
            notifySpaceMutated(spaceId)
        }
    }
}
