package com.khetantechnologies.urjaadmin.model

/**
 * The platform an admin write came from. Admin callables record it in the audit log
 * (specification §5.20). Each app shell passes its own value to `App`.
 */
enum class AdminPlatform(val wireValue: String) {
    ANDROID("android"),
    IOS("ios"),
    DESKTOP("desktop"),
}
