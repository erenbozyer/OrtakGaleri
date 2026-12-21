package com.example.ortakgaleri.data.backend.supabase

import com.example.ortakgaleri.data.backend.AuthService
import com.example.ortakgaleri.data.backend.BackendFactory
import com.example.ortakgaleri.data.backend.MediaStorage
import com.example.ortakgaleri.data.backend.RealtimeChannel
import com.example.ortakgaleri.data.backend.RemoteDataSource
import com.example.ortakgaleri.domain.model.Album
import com.example.ortakgaleri.domain.model.Event
import com.example.ortakgaleri.domain.model.Folder
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.Reaction
import com.example.ortakgaleri.domain.model.ReactionFlyweightFactory
import com.example.ortakgaleri.domain.model.Role
import com.example.ortakgaleri.domain.model.Space
import com.example.ortakgaleri.domain.model.UserSession
import com.example.ortakgaleri.domain.observer.FolderChannel
import com.example.ortakgaleri.domain.observer.GalleryDomainEvent
import com.example.ortakgaleri.domain.state.ScheduledState
import com.example.ortakgaleri.domain.strategy.PermanentArchivePolicy
import com.example.ortakgaleri.domain.strategy.Temporary72hPolicy
import com.example.ortakgaleri.domain.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

class SupabaseAuthService : AuthService {
    @Volatile
    private var current: UserSession = UserSession("user-admin", "Yönetici", Role.ADMIN)

    override suspend fun signInAnonymously(displayName: String): UserSession {
        val guest = UserSession(
            userId = "guest-${UUID.randomUUID().toString().take(6)}",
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

class SupabaseMediaStorage(
    private val supabaseUrl: String,
    private val apiKey: String,
    private val client: OkHttpClient
) : MediaStorage {

    private val bucketName = "photos"

    override suspend fun putOriginal(bucket: String, key: String, bytes: ByteArray): String =
        uploadObject("orig/$bucket/$key", bytes, "image/jpeg")

    override suspend fun putThumbnail(bucket: String, key: String, bytes: ByteArray): String =
        uploadObject("thumb/$bucket/$key", bytes, "image/jpeg")

    private suspend fun uploadObject(objectPath: String, bytes: ByteArray, contentType: String): String =
        withContext(Dispatchers.IO) {
            val cleanPath = objectPath.replace(Regex("[^a-zA-Z0-9._/-]"), "_")
            val url = "$supabaseUrl/storage/v1/object/$bucketName/$cleanPath"
            val req = Request.Builder()
                .url(url)
                .post(bytes.toRequestBody(contentType.toMediaType()))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $apiKey")
                .header("x-upsert", "true")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    throw IllegalStateException("Storage yükleme hatası (${resp.code}): $err")
                }
            }
            "$supabaseUrl/storage/v1/object/public/$bucketName/$cleanPath"
        }

    override suspend fun getOriginal(originalUrl: String): ByteArray =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(originalUrl).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Dosya indirilemedi (${resp.code})")
                }
                resp.body?.bytes() ?: ByteArray(0)
            }
        }

    override suspend fun delete(url: String) =
        withContext(Dispatchers.IO) {
            val marker = "/storage/v1/object/public/$bucketName/"
            val idx = url.indexOf(marker)
            if (idx < 0) return@withContext
            val objectPath = url.substring(idx + marker.length)
            val deleteUrl = "$supabaseUrl/storage/v1/object/$bucketName/$objectPath"
            val req = Request.Builder()
                .url(deleteUrl)
                .delete()
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $apiKey")
                .build()
            client.newCall(req).execute().close()
        }
}

class SupabaseRealtimeChannel(
    private val folderChannel: FolderChannel
) : RealtimeChannel {
    override fun events(): Flow<GalleryDomainEvent> = folderChannel.events

    override fun broadcast(event: GalleryDomainEvent) {
        folderChannel.publish(event)
    }
}

class SupabaseRemoteDataSource(
    private val supabaseUrl: String,
    private val apiKey: String,
    private val client: OkHttpClient,
    private val clock: Clock
) : RemoteDataSource {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override fun loadInitialSpaces(): List<Space> {
        val spacesArr = getArray("$supabaseUrl/rest/v1/spaces?select=*&order=created_at.desc")
        val albumsArr = getArray("$supabaseUrl/rest/v1/albums?select=*&order=created_at.asc")
        val mediaArr = getArray("$supabaseUrl/rest/v1/media_items?select=*&order=uploaded_at.desc")
        val reactArr = getArray("$supabaseUrl/rest/v1/reactions?select=*&order=created_at.asc")

        val reactionsByMedia = mutableMapOf<String, MutableList<Reaction>>()
        for (i in 0 until reactArr.length()) {
            val r = reactArr.getJSONObject(i)
            val mediaId = r.getString("media_id")
            val type = ReactionFlyweightFactory.get(r.getString("code"))
            val created = parseInstant(r.optString("created_at"), clock.now())
            reactionsByMedia.getOrPut(mediaId) { mutableListOf() }
                .add(Reaction(userId = r.getString("user_id"), type = type, createdAt = created))
        }

        val albumsById = linkedMapOf<String, Album>()
        val albumSpaceMap = mutableMapOf<String, String>()
        for (i in 0 until albumsArr.length()) {
            val a = albumsArr.getJSONObject(i)
            val albumId = a.getString("id")
            val spaceId = a.getString("space_id")
            val parentId = if (a.isNull("parent_id")) null else a.optString("parent_id").takeIf { it.isNotBlank() }
            albumsById[albumId] = Album(id = albumId, name = a.getString("name"), parentId = parentId)
            albumSpaceMap[albumId] = spaceId
        }

        for (album in albumsById.values) {
            val pId = album.parentId
            if (pId != null) {
                albumsById[pId]?.add(album)
            }
        }

        for (i in 0 until mediaArr.length()) {
            val m = mediaArr.getJSONObject(i)
            val mediaId = m.getString("id")
            val albumId = m.getString("album_id")
            val exifObj = m.optJSONObject("exif_summary") ?: JSONObject()
            val exifMap = linkedMapOf<String, String>()
            val keys = exifObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                exifMap[k] = exifObj.optString(k)
            }
            val item = MediaItem(
                id = mediaId,
                name = m.getString("name"),
                sizeBytes = m.optLong("size_bytes", 0L),
                thumbnailUrl = m.getString("thumbnail_url"),
                originalUrl = m.getString("original_url"),
                uploaderId = m.optString("uploader_id", ""),
                capturedAt = parseInstant(m.optString("captured_at"), clock.now()),
                uploadedAt = parseInstant(m.optString("uploaded_at"), clock.now()),
                expiresAt = if (m.isNull("expires_at")) null else parseInstant(m.optString("expires_at"), clock.now()),
                exifSummary = exifMap,
                downloadCount = m.optInt("download_count", 0),
                reactions = reactionsByMedia[mediaId].orEmpty(),
                widthPx = m.optInt("width_px", 1920),
                heightPx = m.optInt("height_px", 1080),
                colorSeed = m.optInt("color_seed", 0)
            )
            albumsById[albumId]?.add(item)
        }

        val now = clock.now()
        val result = mutableListOf<Space>()
        for (i in 0 until spacesArr.length()) {
            val s = spacesArr.getJSONObject(i)
            val spaceId = s.getString("id")
            val name = s.getString("name")
            val kind = s.optString("kind", "FOLDER")
            val joinCode = s.getString("join_code")
            val createdBy = s.optString("created_by", "user-admin")
            val policyId = s.optString("storage_policy_id", "permanent")
            val policy = if (policyId == "temp_72h") Temporary72hPolicy() else PermanentArchivePolicy()

            val rootAlbum = albumsById.values.firstOrNull { albumSpaceMap[it.id] == spaceId && it.parentId == null }
                ?: Album(id = "album-$spaceId", name = name)

            if (kind == "EVENT") {
                val startsAt = parseInstant(s.optString("starts_at"), now)
                val endsAt = parseInstant(s.optString("ends_at"), now.plusSeconds(3600 * 12))
                val state = ScheduledState.next(now, startsAt, endsAt)
                result += Event(
                    id = spaceId,
                    name = name,
                    joinCode = joinCode,
                    rootAlbum = rootAlbum,
                    createdBy = createdBy,
                    storagePolicy = policy,
                    startsAt = startsAt,
                    endsAt = endsAt,
                    state = state,
                    allowGuestUpload = s.optBoolean("allow_guest_upload", true)
                )
            } else {
                result += Folder(
                    id = spaceId,
                    name = name,
                    joinCode = joinCode,
                    rootAlbum = rootAlbum,
                    createdBy = createdBy,
                    storagePolicy = policy
                )
            }
        }
        return result
    }

    override fun upsertSpace(space: Space) {
        val body = JSONObject().apply {
            put("id", space.id)
            put("name", space.name)
            put("kind", if (space is Event) "EVENT" else "FOLDER")
            put("join_code", space.joinCode)
            put("created_by", space.createdBy)
            put("storage_policy_id", space.storagePolicy.id)
            if (space is Event) {
                put("starts_at", space.startsAt.toString())
                put("ends_at", space.endsAt.toString())
                put("allow_guest_upload", space.allowGuestUpload)
            }
        }
        postUpsert("$supabaseUrl/rest/v1/spaces", body)
        upsertAlbum(space.id, space.rootAlbum)
    }

    override fun deleteSpace(spaceId: String) {
        sendDelete("$supabaseUrl/rest/v1/spaces?id=eq.$spaceId")
    }

    override fun upsertAlbum(spaceId: String, album: Album) {
        val body = JSONObject().apply {
            put("id", album.id)
            put("space_id", spaceId)
            put("parent_id", album.parentId ?: JSONObject.NULL)
            put("name", album.name)
        }
        postUpsert("$supabaseUrl/rest/v1/albums", body)
    }

    override fun appendMedia(spaceId: String, albumId: String, item: MediaItem) {
        val exifJson = JSONObject()
        item.exifSummary.forEach { (k, v) -> exifJson.put(k, v) }
        val body = JSONObject().apply {
            put("id", item.id)
            put("space_id", spaceId)
            put("album_id", albumId)
            put("name", item.name)
            put("size_bytes", item.sizeBytes)
            put("thumbnail_url", item.thumbnailUrl)
            put("original_url", item.originalUrl)
            put("uploader_id", item.uploaderId)
            put("captured_at", item.capturedAt.toString())
            put("uploaded_at", item.uploadedAt.toString())
            put("expires_at", item.expiresAt?.toString() ?: JSONObject.NULL)
            put("exif_summary", exifJson)
            put("download_count", item.downloadCount)
            put("width_px", item.widthPx)
            put("height_px", item.heightPx)
            put("color_seed", item.colorSeed)
        }
        postUpsert("$supabaseUrl/rest/v1/media_items", body)
    }

    override fun deleteMedia(mediaId: String) {
        sendDelete("$supabaseUrl/rest/v1/media_items?id=eq.$mediaId")
    }

    override fun addReaction(mediaId: String, reaction: Reaction) {
        val body = JSONObject().apply {
            put("media_id", mediaId)
            put("user_id", reaction.userId)
            put("code", reaction.type.code)
            put("created_at", reaction.createdAt.toString())
        }
        val req = Request.Builder()
            .url("$supabaseUrl/rest/v1/reactions")
            .post(body.toString().toRequestBody(jsonMediaType))
            .header("apikey", apiKey)
            .header("Authorization", "Bearer $apiKey")
            .header("Prefer", "return=minimal")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Supabase reaction hatası (${resp.code}): ${resp.body?.string()}")
            }
        }
    }

    private fun getArray(url: String): JSONArray {
        val req = Request.Builder()
            .url(url)
            .get()
            .header("apikey", apiKey)
            .header("Authorization", "Bearer $apiKey")
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Supabase okuma hatası (${resp.code}): $raw")
            }
            return if (raw.isBlank()) JSONArray() else JSONArray(raw)
        }
    }

    private fun postUpsert(url: String, body: JSONObject) {
        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMediaType))
            .header("apikey", apiKey)
            .header("Authorization", "Bearer $apiKey")
            .header("Prefer", "resolution=merge-duplicates,return=minimal")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Supabase yazma hatası (${resp.code}): ${resp.body?.string()}")
            }
        }
    }

    private fun sendDelete(url: String) {
        val req = Request.Builder()
            .url(url)
            .delete()
            .header("apikey", apiKey)
            .header("Authorization", "Bearer $apiKey")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Supabase silme hatası (${resp.code}): ${resp.body?.string()}")
            }
        }
    }

    private fun parseInstant(raw: String?, fallback: Instant): Instant =
        if (raw.isNullOrBlank() || raw == "null") fallback
        else runCatching { Instant.parse(raw) }.getOrDefault(fallback)
}

/**
 * Concrete Abstract Factory backed by real Supabase Postgres + Storage REST APIs.
 */
class SupabaseBackendFactory(
    supabaseUrl: String,
    apiKey: String,
    clock: Clock,
    folderChannel: FolderChannel
) : BackendFactory {
    override val providerName: String = "SupabaseBackendFactory (Postgres + Storage)"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val authService = SupabaseAuthService()
    private val mediaStorage = SupabaseMediaStorage(supabaseUrl, apiKey, client)
    private val realtimeChannel = SupabaseRealtimeChannel(folderChannel)
    private val remoteDataSource = SupabaseRemoteDataSource(supabaseUrl, apiKey, client, clock)

    override fun auth(): AuthService = authService
    override fun storage(): MediaStorage = mediaStorage
    override fun realtime(): RealtimeChannel = realtimeChannel
    override fun remote(): RemoteDataSource = remoteDataSource
}
