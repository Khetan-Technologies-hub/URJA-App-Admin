package com.khetantechnologies.urjaadmin.model

import com.khetantechnologies.urjaadmin.config.AppConfig

/**
 * SyncStatus enum — owns its wire mapping with a safe fallback.
 * 
 * Wire conventions: syncStatus lifecycles (PENDING → SYNCED | FAILED) stamped by backend triggers.
 * Enums own their wire mapping: fromWire(value) companions with safe fallback.
 */
enum class SyncStatus {
    PENDING, SYNCED, FAILED;

    companion object {
        /** Safe fallback from wire string. Never crashes on unknown input. */
        fun fromWire(value: String?): SyncStatus = when (value?.uppercase()) {
            "PENDING", "PENDING_SYNC" -> PENDING
            "SYNCED", "SYNCED_OK" -> SYNCED
            "FAILED", "SYNC_FAILED" -> FAILED
            else -> PENDING // safe fallback
        }

        /** Convert to wire string. */
        fun toWire(status: SyncStatus): String = when (status) {
            PENDING -> AppConfig.SYNC_STATUS_PENDING
            SYNCED -> AppConfig.SYNC_STATUS_SYNCED
            FAILED -> AppConfig.SYNC_STATUS_FAILED
        }
    }
}