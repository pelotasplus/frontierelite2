package dev.pelotasplus.frontier.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.pelotasplus.frontier.ui.App

fun main() {
    // In the menu of macOS, else "MainKt" when Gradle starts it. Before anything of AWT.
    System.setProperty("apple.awt.application.name", "Frontier")
    application {
        Window(::exitApplication, rememberWindowState(size = DpSize(1000.dp, 800.dp)), title = "Frontier: Elite II") { App() }
    }
}
