package com.khetantechnologies.urjaadmin

/**
 * Platform interface — native SDKs stay native, no expect/actual.
 * Each platform provides its own Platform implementation.
 * 
 * Convention: AndroidPlatform, IOSPlatform, DesktopPlatform per platform module.
 * Naming: Android*/IOS*/Desktop*Repository for platform capabilities.
 */
interface Platform {
    val name: String
    val baseUrl: String
    val authToken: String
}