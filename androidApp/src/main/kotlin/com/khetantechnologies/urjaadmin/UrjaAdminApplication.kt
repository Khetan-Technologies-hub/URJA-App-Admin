package com.khetantechnologies.urjaadmin

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.khetantechnologies.urjaadmin.auth.AdminServices
import com.khetantechnologies.urjaadmin.auth.CredentialManagerGoogleSignIn
import com.khetantechnologies.urjaadmin.auth.KeystoreTokenStore
import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import java.lang.ref.WeakReference

/**
 * Builds [AdminServices] once per process, so the session survives configuration changes, and
 * tracks the resumed activity that Credential Manager needs to show its sign-in sheet.
 */
class UrjaAdminApplication : Application() {
    private var resumedActivity: WeakReference<Activity>? = null

    val services: AdminServices by lazy {
        AdminServices(
            config = FirebaseFunctionsConfig.fromSettings(
                projectId = BuildConfig.URJA_FIREBASE_PROJECT_ID,
                region = BuildConfig.URJA_FIREBASE_REGION,
                apiKey = BuildConfig.URJA_FIREBASE_API_KEY,
                emulatorBaseUrl = BuildConfig.URJA_FUNCTIONS_EMULATOR_URL,
                authEmulatorUrl = BuildConfig.URJA_AUTH_EMULATOR_URL,
            ),
            google = CredentialManagerGoogleSignIn(
                appContext = this,
                currentActivity = { resumedActivity?.get() },
                webClientId = BuildConfig.URJA_GOOGLE_WEB_CLIENT_ID,
            ),
            store = KeystoreTokenStore(this),
        )
    }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                resumedActivity = WeakReference(activity)
            }

            override fun onActivityPaused(activity: Activity) {
                if (resumedActivity?.get() === activity) resumedActivity = null
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
