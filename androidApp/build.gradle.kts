import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// Firebase SDK for Android features beyond sign-in (App Check, messaging, ...). Sign-in itself uses
// the shared REST core. google-services.json is git-ignored: put it in androidApp/ locally, and the
// plugin is only applied when it is there, so clones without it still build.
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.googleServices.get().pluginId)
} else {
    logger.lifecycle("androidApp: google-services.json not found; Firebase SDK config is not applied")
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
// Firebase and Google sign-in settings come from local.properties (never committed) or the
// environment, so no key or client ID is stored in the repository. See local.properties.example.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun urjaSetting(key: String): String =
    (localProperties.getProperty(key) ?: System.getenv(key.uppercase().replace('.', '_')) ?: "")
        .replace("\\", "\\\\").replace("\"", "\\\"")

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.playServicesAuth)
    implementation(libs.googleid)
    // Add Firebase products here without versions (e.g. libs for App Check) when a feature needs them.
    implementation(platform(libs.firebase.bom))

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

android {
    namespace = "com.khetantechnologies.urjaadmin"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.khetantechnologies.urjaadmin"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "URJA_FIREBASE_PROJECT_ID", "\"${urjaSetting("urja.firebase.projectId")}\"")
        buildConfigField("String", "URJA_FIREBASE_REGION", "\"${urjaSetting("urja.firebase.region")}\"")
        buildConfigField("String", "URJA_FIREBASE_API_KEY", "\"${urjaSetting("urja.firebase.apiKey")}\"")
        buildConfigField("String", "URJA_GOOGLE_WEB_CLIENT_ID", "\"${urjaSetting("urja.google.webClientId")}\"")
        buildConfigField("String", "URJA_AUTH_EMULATOR_URL", "\"${urjaSetting("urja.android.authEmulatorUrl")}\"")
        buildConfigField("String", "URJA_FUNCTIONS_EMULATOR_URL", "\"${urjaSetting("urja.android.functionsEmulatorUrl")}\"")
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}
