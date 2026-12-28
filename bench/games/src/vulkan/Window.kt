@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.wcstr
import platform.windows.CreateWindowExW
import platform.windows.DefWindowProcW
import platform.windows.DestroyWindow
import platform.windows.DispatchMessageW
import platform.windows.GetModuleHandleW
import platform.windows.HWND
import platform.windows.LPARAM
import platform.windows.LRESULT
import platform.windows.MSG
import platform.windows.PM_REMOVE
import platform.windows.PeekMessageW
import platform.windows.RECT
import platform.windows.AdjustWindowRect
import platform.windows.RegisterClassExW
import platform.windows.SW_SHOWNOACTIVATE
import platform.windows.ShowWindow
import platform.windows.TranslateMessage
import platform.windows.UINT
import platform.windows.WNDCLASSEXW
import platform.windows.WPARAM
import platform.windows.WS_OVERLAPPEDWINDOW
import platform.windows.WM_CLOSE

private var isClosed = false

private fun handleMessage(window: HWND?, message: UINT, first: WPARAM, second: LPARAM): LRESULT {
    if (message.toInt() != WM_CLOSE) return DefWindowProcW(window, message, first, second)
    isClosed = true
    return 0
}

class Window(title: String, width: Int, height: Int) : AutoCloseable {
    val module = GetModuleHandleW(null)

    val handle: HWND = memScoped {
        val description = alloc<WNDCLASSEXW> {
            cbSize = sizeOf<WNDCLASSEXW>().toUInt()
            lpfnWndProc = staticCFunction(::handleMessage)
            hInstance = module
            lpszClassName = CLASS.wcstr.getPointer(memScope)
        }
        check(RegisterClassExW(description.ptr).toInt() != 0) { "Cannot register the window class" }
        val frame = alloc<RECT> {
            right = width
            bottom = height
        }
        val style = WS_OVERLAPPEDWINDOW.toUInt()
        AdjustWindowRect(frame.ptr, style, 0)
        val created = CreateWindowExW(
            0u, CLASS, title, style, 100, 100, frame.right - frame.left, frame.bottom - frame.top, null, null, module, null,
        )
        checkNotNull(created) { "Cannot create the window" }
    }

    val isOpen get() = !isClosed

    init {
        ShowWindow(handle, SW_SHOWNOACTIVATE)
    }

    fun handleMessages() = memScoped {
        val message = alloc<MSG>()
        while (PeekMessageW(message.ptr, null, 0u, 0u, PM_REMOVE.toUInt()) != 0) {
            TranslateMessage(message.ptr)
            DispatchMessageW(message.ptr)
        }
    }

    override fun close() {
        DestroyWindow(handle)
    }

    private companion object {
        const val CLASS = "SoraGame"
    }
}
