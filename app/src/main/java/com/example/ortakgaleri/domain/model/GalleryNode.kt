package com.example.ortakgaleri.domain.model

import java.time.Instant

/**
 * Composite pattern: Component interface unifying MediaItem (Leaf) and Album (Composite).
 */
sealed interface GalleryNode {
    val id: String
    val name: String
    fun mediaCount(): Int
    fun totalSizeBytes(): Long
    fun flattenMedia(): List<MediaItem>
}

data class MediaItem(
    override val id: String,
    override val name: String,
    val sizeBytes: Long,
    val thumbnailUrl: String,
    val originalUrl: String,
    val uploaderId: String,
    val capturedAt: Instant,
    val uploadedAt: Instant,
    val expiresAt: Instant? = null,
    val exifSummary: Map<String, String> = emptyMap(),
    val downloadCount: Int = 0,
    val reactions: List<Reaction> = emptyList(),
    val widthPx: Int = 1920,
    val heightPx: Int = 1080,
    val colorSeed: Int = 0
) : GalleryNode {
    fun uploaderDisplayName(): String =
        exifSummary["Yükleyen"]?.takeIf { it.isNotBlank() } ?: uploaderId

    override fun mediaCount(): Int = 1
    override fun totalSizeBytes(): Long = sizeBytes
    override fun flattenMedia(): List<MediaItem> = listOf(this)
}

class Album(
    override val id: String,
    override val name: String,
    val parentId: String? = null
) : GalleryNode {
    private val children = mutableListOf<GalleryNode>()

    fun children(): List<GalleryNode> = children.toList()

    fun add(node: GalleryNode) {
        if (children.none { it.id == node.id }) {
            children += node
        }
    }

    fun replaceMedia(updated: MediaItem): Boolean {
        val index = children.indexOfFirst { it.id == updated.id }
        if (index >= 0) {
            children[index] = updated
            return true
        }
        return children.filterIsInstance<Album>().any { it.replaceMedia(updated) }
    }

    fun remove(nodeId: String): Boolean {
        val removed = children.removeAll { it.id == nodeId }
        if (removed) return true
        return children.filterIsInstance<Album>().any { it.remove(nodeId) }
    }

    fun findAlbum(albumId: String): Album? {
        if (id == albumId) return this
        for (child in children) {
            if (child is Album) {
                val found = child.findAlbum(albumId)
                if (found != null) return found
            }
        }
        return null
    }

    fun findMedia(mediaId: String): MediaItem? {
        for (child in children) {
            when (child) {
                is MediaItem -> if (child.id == mediaId) return child
                is Album -> {
                    val found = child.findMedia(mediaId)
                    if (found != null) return found
                }
            }
        }
        return null
    }

    override fun mediaCount(): Int = children.sumOf { it.mediaCount() }

    override fun totalSizeBytes(): Long = children.sumOf { it.totalSizeBytes() }

    override fun flattenMedia(): List<MediaItem> = children.flatMap { it.flattenMedia() }

    fun copyTree(): Album {
        val cloned = Album(id = id, name = name, parentId = parentId)
        for (child in children) {
            when (child) {
                is MediaItem -> cloned.add(child)
                is Album -> cloned.add(child.copyTree())
            }
        }
        return cloned
    }
}
