import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.java.keyring)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.compose.foundation)
    testImplementation(compose.desktop.currentOs)
    testImplementation(libs.compose.uiTest)
    testImplementation(libs.ktor.client.core)
    testImplementation(libs.ktor.client.cio)
}

// Firebase and Google OAuth settings are read from local.properties (never committed) or the
// environment and written into a generated resource at build time. See local.properties.example.
val urjaSettingKeys = listOf(
    "urja.firebase.projectId",
    "urja.firebase.region",
    "urja.firebase.apiKey",
    "urja.google.desktopClientId",
    "urja.google.desktopClientSecret",
    "urja.authEmulatorUrl",
    "urja.functionsEmulatorUrl",
)
val urjaSettings: Map<String, String> = run {
    val local = Properties().apply {
        rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    urjaSettingKeys.associateWith { key ->
        local.getProperty(key) ?: providers.environmentVariable(key.uppercase().replace('.', '_')).orNull ?: ""
    }
}
val generateUrjaConfig by tasks.registering {
    val outputDir = layout.buildDirectory.dir("generated/urjaConfig")
    val settings = urjaSettings
    inputs.property("settings", settings)
    outputs.dir(outputDir)
    doLast {
        val props = Properties().apply { settings.forEach { (key, value) -> setProperty(key, value) } }
        val file = outputDir.get().file("urja-config.properties").asFile
        file.parentFile.mkdirs()
        file.outputStream().use { props.store(it, "Generated from local.properties; do not commit") }
    }
}
sourceSets.main {
    resources.srcDir(generateUrjaConfig)
}

compose.desktop {
    application {
        mainClass = "com.khetantechnologies.urjaadmin.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "com.khetantechnologies.urjaadmin"
            packageVersion = "1.0.0"
        }
    }
}
