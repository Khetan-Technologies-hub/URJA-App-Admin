package com.khetantechnologies.urjaadmin

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "URJAAdmin",
    ) {
        UrjaAdminApp()
    }
}

/** Core app composable using the new KMP Architecture v2. */
@Composable
fun UrjaAdminApp() {
    MaterialTheme {
        UrjaAdminScreen()
    }
}

/** Main screen using architecture v2 patterns. */
@Composable
fun UrjaAdminScreen() {
    var showContent by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.primaryContainer)
            .safeContentPadding()
            .fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Button(onClick = { showContent = !showContent }) {
            Text(text = com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry.t(
                com.khetantechnologies.urjaadmin.i18n.Strings.loading
            ))
        }
        AnimatedVisibility(showContent) {
            GreetingPreview()
        }
    }
}

/** Preview composable for the greeting. */
@Composable
fun GreetingPreview() {
    val greeting = com.khetantechnologies.urjaadmin.Greeting().greet()
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = greeting)
    }
}