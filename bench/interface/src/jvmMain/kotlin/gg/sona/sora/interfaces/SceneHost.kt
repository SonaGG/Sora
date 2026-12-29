@file:OptIn(InternalComposeUiApi::class)

package gg.sona.sora.interfaces

import androidx.compose.runtime.Composable
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

class SceneHost(private val width: Int, private val height: Int, content: @Composable () -> Unit) : FrameHost {
    private val recomposer = FrameRecomposer(Dispatchers.Unconfined)
    private val scene = CanvasLayersComposeScene(recomposer, Density(1f), size = IntSize(width, height))
    private val recorder = PictureRecorder()

    init {
        scene.setContent(recomposer.compositionContext, content)
    }

    override fun render(nanoseconds: Long): Int {
        recomposer.performFrame(nanoseconds)
        scene.measureAndLayout()
        val canvas = recorder.beginRecording(Rect.makeWH(width.toFloat(), height.toFloat()))
        scene.draw(canvas.asComposeCanvas())
        return recorder.finishRecordingAsPicture().use { it.approximateOpCount }
    }

    override fun capture(): ByteArray {
        val surface = Surface.makeRasterN32Premul(width, height)
        scene.draw(surface.canvas.asComposeCanvas())
        return checkNotNull(surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)).bytes
    }

    override fun close() {
        scene.close()
        recomposer.close()
    }
}
