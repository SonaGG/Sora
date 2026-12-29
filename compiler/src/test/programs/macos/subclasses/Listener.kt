@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
package subclasses

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import platform.Foundation.NSNotification
import platform.darwin.NSObject

class Listener : NSObject() {
    var count = 0

    @ObjCAction
    fun received(notification: NSNotification) {
        count++
        println("received ${notification.name}")
    }
}
