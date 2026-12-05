package com.crownloop.desktop

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.crownloop.ui.CrownloopApp
import com.crownloop.ui.GameController

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Crownloop",
        // Phone-like portrait window: the shared layout is designed for portrait.
        state = rememberWindowState(size = DpSize(520.dp, 980.dp)),
    ) {
        val scope = rememberCoroutineScope()
        val controller = remember { GameController(scope) }
        CrownloopApp(controller)
    }
}
