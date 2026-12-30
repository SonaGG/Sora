package window

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import platform.AppKit.NSApp
import platform.AppKit.NSApplication
import platform.AppKit.NSApplicationActivationPolicy

fun main(arguments: Array<String>) {
    val application = NSApplication.sharedApplication()
    application.setActivationPolicy(NSApplicationActivationPolicy.NSApplicationActivationPolicyRegular)
    val seconds = arguments.firstOrNull()?.toInt()
    Window("Sora", DpSize(720.dp, 560.dp)) { Screen(seconds) }
    application.activateIgnoringOtherApps(true)
    NSApp?.run()
}
