package com.example.ortakgaleri.domain.model

import java.time.Instant

/**
 * Flyweight pattern: Immutable shared reaction definitions.
 */
data class ReactionType(
    val code: String,
    val emoji: String,
    val label: String
)

object ReactionFlyweightFactory {
    private val defaults = mapOf(
        "heart" to ReactionType("heart", "❤️", "Harika"),
        "fire" to ReactionType("fire", "🔥", "Efsane"),
        "laugh" to ReactionType("laugh", "😂", "Komik"),
        "clap" to ReactionType("clap", "👏", "Alkış")
    )

    private val pool = HashMap<String, ReactionType>(defaults)

    fun get(code: String): ReactionType {
        val normalized = code.trim().lowercase()
        return pool.getOrPut(normalized) {
            ReactionType(code = normalized, emoji = "⭐", label = normalized)
        }
    }

    fun all(): List<ReactionType> = defaults.values.toList()

    fun poolSize(): Int = pool.size
}

data class Reaction(
    val userId: String,
    val type: ReactionType,
    val createdAt: Instant
)
