package com.example.ortakgaleri.domain.model

enum class Role(
    val displayName: String,
    val canManageFolders: Boolean,
    val canUpload: Boolean,
    val canDelete: Boolean
) {
    ADMIN("Yönetici", canManageFolders = true, canUpload = true, canDelete = true),
    GUEST("Misafir", canManageFolders = false, canUpload = true, canDelete = false)
}

data class UserSession(
    val userId: String,
    val displayName: String,
    val role: Role
)
