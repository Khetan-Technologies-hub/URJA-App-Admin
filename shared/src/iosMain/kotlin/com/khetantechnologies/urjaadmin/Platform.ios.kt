package com.khetantechnologies.urjaadmin

import platform.UIKit.UIDevice

class IOSPlatform : Platform() {
    override val name: String = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
    override val baseUrl: String = "https://api.urjaadmin.com"
    override val authToken: String = "" // Obtained from auth session
}

actual fun getPlatform(): Platform = IOSPlatform()