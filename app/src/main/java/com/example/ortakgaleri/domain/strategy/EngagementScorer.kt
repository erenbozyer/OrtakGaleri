package com.example.ortakgaleri.domain.strategy

import com.example.ortakgaleri.domain.model.MediaItem

/**
 * Strategy pattern: Pluggable ranking formula for the "Best 10" highlight list.
 */
interface EngagementScorer {
    val id: String
    val displayName: String
    fun score(item: MediaItem): Int
}

class WeightedEngagementScorer : EngagementScorer {
    override val id: String = "weighted"
    override val displayName: String = "İndirme ×3 + Emoji ×1"

    override fun score(item: MediaItem): Int =
        item.downloadCount * 3 + item.reactions.size
}

class ReactionFirstScorer : EngagementScorer {
    override val id: String = "reaction_first"
    override val displayName: String = "Emoji ×4 + İndirme ×1"

    override fun score(item: MediaItem): Int =
        item.reactions.size * 4 + item.downloadCount
}
