package com.khetantechnologies.urjaadmin

import android.os.Build

class AndroidPlatform : Platform() {
    override val name: String = "Android ${Build.VERSION.SDK_INT}"
    override val baseUrl: String = "https://api.urjaadmin.com"
    override val authToken: String = "" // Obtained from auth session
}

actual fun getPlatform(): Platform = AndroidPlatform()