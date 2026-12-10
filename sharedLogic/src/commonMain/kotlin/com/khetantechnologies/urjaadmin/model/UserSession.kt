package com.khetantechnologies.urjaadmin.model

/** The signed-in account as the app sees it. Built from the Firebase ID token's claims. */
data class UserSession(
    val userId: String = "",
    val email: String? = null,
    val displayName: String? = null,
    /** Resolved by [com.khetantechnologies.urjaadmin.auth.resolveAdminRole]; `null` means access denied. */
    val role: AdminRole? = null,
    /** Sports this account may score (`sportIds` claim, #20). Only meaningful for a scorer. */
    val assignedSportIds: List<String> = emptyList(),
)
