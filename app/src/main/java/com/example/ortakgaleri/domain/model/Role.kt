package com.example.ortakgaleri.domain.model

enum class Role(
    val displayName: String,
    val canUpload: Boolean,
    val canDelete: Boolean,
    val canManageEvent: Boolean
) {
    ADMIN("Yönetici", canUpload = true, canDelete = true, canManageEvent = true),
    UPLOADER("Yükleyici", canUpload = true, canDelete = false, canManageEvent = false),
    VIEWER("İzleyici", canUpload = false, canDelete = false, canManageEvent = false),
    GUEST("Misafir", canUpload = true, canDelete = false, canManageEvent = false)
}

data class UserSession(
    val userId: String,
    val displayName: String,
    val role: Role
)
