package com.example.ortakgaleri.domain.strategy

import java.time.Duration
import java.time.Instant

/**
 * Strategy pattern: Storage retention and bucket selection policy.
 */
interface StoragePolicy {
    val id: String
    val displayName: String
    val bucket: String
    fun expiresAt(uploadedAt: Instant): Instant?
}

class Temporary72hPolicy : StoragePolicy {
    override val id: String = "temp_72h"
    override val displayName: String = "72 Saat Geçici"
    override val bucket: String = "temp-72h"

    override fun expiresAt(uploadedAt: Instant): Instant =
        uploadedAt.plus(Duration.ofHours(72))
}

class PermanentArchivePolicy : StoragePolicy {
    override val id: String = "permanent"
    override val displayName: String = "Kalıcı Arşiv"
    override val bucket: String = "archive-permanent"

    override fun expiresAt(uploadedAt: Instant): Instant? = null
}
