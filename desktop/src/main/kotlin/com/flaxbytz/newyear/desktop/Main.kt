package com.flaxbytz.newyear.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import javax.imageio.ImageIO

fun main() {
    val store = Store()
    val build = BuildInfo.load()
    application {
        val controller = remember { AppController(store, build) { exitApplication() } }
        LaunchedEffect(Unit) { controller.start() }
        val windowState = rememberWindowState(placement = WindowPlacement.Maximized, width = 1100.dp, height = 800.dp)
        val icon = remember {
            BuildInfo::class.java.getResourceAsStream("/icon.png")!!.use {
                BitmapPainter(ImageIO.read(it).toComposeImageBitmap())
            }
        }
        Window(onCloseRequest = controller::quit, state = windowState, title = "NewYear", icon = icon) {
            LaunchedEffect(controller.focusRequest) {
                if (controller.focusRequest > 0) {
                    windowState.isMinimized = false
                    window.toFront()
                    window.requestFocus()
                }
            }
            AppScreen(controller)
        }
    }
}
