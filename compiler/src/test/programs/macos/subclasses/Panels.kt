@file:OptIn(ExperimentalForeignApi::class)

package subclasses

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.AppKit.NSEvent
import platform.AppKit.NSView
import platform.Foundation.NSMakePoint
import platform.Foundation.NSMakeRect

class Panels {
    private var changes = 0

    private val panel = object : NSView(NSMakeRect(10.0, 20.0, 30.0, 40.0)) {
        override fun acceptsFirstResponder() = true

        override fun mouseDown(event: NSEvent) = Unit

        override fun viewDidMoveToSuperview() {
            changes++
            alphaValue = 0.5
        }

        fun positions(): String {
            val inside = convertPoint(NSMakePoint(1.0, 2.0), toView = superview).useContents { "$x $y" }
            val outside = convertPoint(NSMakePoint(11.0, 22.0), fromView = superview).useContents { "$x $y" }
            return "$inside, $outside, ${bounds.useContents { "${size.width} ${size.height}" }}"
        }
    }

    fun describe(): String {
        val holder = NSView(NSMakeRect(0.0, 0.0, 100.0, 100.0))
        holder.addSubview(panel)
        return "$changes, ${panel.positions()}, ${panel.alphaValue}, ${panel.acceptsFirstResponder}"
    }
}
