package com.khetantechnologies.urjaadmin.model

data class UserSession(
    val userId: String = "",
    val displayName: String? = null,
    /** From the `role` custom claim; `null` means no admin role (access denied). */
    val role: AdminRole? = null,
)
