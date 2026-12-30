@file:OptIn(ExperimentalCoroutinesApi::class)

package gg.sona.sora.interfaces

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import com.compose.sdl.node.ComposeRootHost
import com.compose.sdl.text.font.projectFontFamilyResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

class RootHost(private val width: Int, private val height: Int, content: @Composable () -> Unit) : FrameHost {
    private val dispatcher = FrameDispatcher()
    private val clock = BroadcastFrameClock()
    private val scope = CoroutineScope(dispatcher + clock)
    private val host = ComposeRootHost(1f)
    private val recomposer = Recomposer(scope.coroutineContext)
    private val recorder = PictureRecorder()

    init {
        Dispatchers.setMain(dispatcher)
        host.attach()
        scope.launch(start = CoroutineStart.UNDISPATCHED) { recomposer.runRecomposeAndApplyChanges() }
        Composition(host.applier, recomposer).setContent { Provide(content) }
    }

    override fun render(nanoseconds: Long): Int {
        dispatcher.drain()
        clock.sendFrame(nanoseconds)
        host.sendAnimationFrame(nanoseconds)
        dispatcher.drain()
        host.setConstraints(width, height)
        host.measureAndLayout()
        val canvas = recorder.beginRecording(Rect.makeWH(width.toFloat(), height.toFloat()))
        host.drawRoot(canvas.asComposeCanvas())
        val picture = recorder.finishRecordingAsPicture()
        return picture.approximateOpCount.also { picture.close() }
    }

    override fun capture(): ByteArray {
        val surface = Surface.makeRasterN32Premul(width, height)
        host.drawRoot(surface.canvas.asComposeCanvas())
        return checkNotNull(surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)).bytes
    }

    override fun close() {
        recomposer.cancel()
        scope.cancel()
        Dispatchers.resetMain()
    }

    @Composable
    private fun Provide(content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalDensity provides host.density,
            LocalLayoutDirection provides host.layoutDirection,
            LocalFocusManager provides host.focusManager,
            LocalGraphicsContext provides host.graphicsContext,
            LocalViewConfiguration provides host.viewConfiguration,
            LocalInputModeManager provides host.inputModeManager,
            LocalHapticFeedback provides host.hapticFeedback,
            LocalWindowInfo provides host.windowInfo,
            LocalFontFamilyResolver provides projectFontFamilyResolver,
        ) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}
