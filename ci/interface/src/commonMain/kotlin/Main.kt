@file:OptIn(ExperimentalComposeUiApi::class)

package screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image

fun coroutines() = runBlocking {
    val parts = (1..100).map { part ->
        async(Dispatchers.Default) {
            delay(1)
            part
        }
    }
    println("coroutines ${parts.awaitAll().sum()}")
}

fun colorOf(image: Image, x: Int, y: Int): String = Bitmap.makeFromImage(image).getColor(x, y).toUInt().toString(16)

fun rendering() {
    val scene = ImageComposeScene(width = 64, height = 64) {
        var color by remember { mutableStateOf(Color.Red) }
        LaunchedEffect(Unit) { color = Color.Blue }
        Box(Modifier.fillMaxSize().background(color)) {
            Box(Modifier.size(16.dp).background(Color.Green))
            BasicText("Sora")
        }
    }
    var image = scene.render(0)
    repeat(3) { frame -> image = scene.render((frame + 1) * 16_000_000L) }
    println("rendering ${colorOf(image, 60, 60)} ${colorOf(image, 1, 15)}")
    scene.close()
}

fun main() {
    coroutines()
    rendering()
}
