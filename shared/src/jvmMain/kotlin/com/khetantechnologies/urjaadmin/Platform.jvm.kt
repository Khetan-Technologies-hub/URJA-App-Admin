package com.khetantechnologies.urjaadmin

class JvmPlatform : Platform() {
    override val name: String = "JVM ${System.getProperty("java.version")}"
    override val baseUrl: String = "https://api.urjaadmin.com"
    override val authToken: String = "" // Obtained from auth session
}

actual fun getPlatform(): Platform = JvmPlatform()