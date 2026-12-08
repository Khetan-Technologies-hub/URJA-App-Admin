package com.khetantechnologies.urjaadmin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    // Registered before onStart, as activity-result launchers must be.
    private val location = AndroidCurrentLocation(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val services = (application as UrjaAdminApplication).services

        setContent {
            App(services, location = location)
        }
    }
}
