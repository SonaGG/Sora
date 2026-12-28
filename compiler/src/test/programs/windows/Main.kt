@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package windows

import kotlinx.cinterop.*
import platform.windows.*
import platform.posix.uint32_tVar
import platform.zlib.*

fun main() {
    println(GetCurrentProcessId() > 0u)
    println(lstrlenW("wide \u4f60"))
    println(MulDiv(6, 7, 2))
    memScoped {
        val time = alloc<SYSTEMTIME>()
        time.wYear = 2024u; time.wMonth = 2u; time.wDay = 29u
        val file = alloc<FILETIME>()
        println(SystemTimeToFileTime(time.ptr, file.ptr))
        println("${file.dwHighDateTime} ${file.dwLowDateTime}")
        val rect = alloc<RECT>()
        println(SetRect(rect.ptr, 1, 2, 30, 40))
        println(OffsetRect(rect.ptr, 5, 5))
        println("${rect.left} ${rect.top} ${rect.right} ${rect.bottom}")
        val point = cValue<POINT> { x = 10; y = 10 }
        println(PtInRect(rect.ptr, point))
        println(point.useContents { x + y })
        val dcb = alloc<DCB>()
        dcb.fBinary = 1u; dcb.fDtrControl = 3u; dcb.fParity = 0u; dcb.fNull = 1u
        println("${dcb.fBinary} ${dcb.fDtrControl} ${dcb.fParity} ${dcb.fNull} ${dcb.fRtsControl}")
        val large = alloc<LARGE_INTEGER>()
        println(QueryPerformanceFrequency(large.ptr))
        println(large.QuadPart > 0)
        val name = allocArray<WCHARVar>(100)
        println(GetEnvironmentVariableW("SORA_NOT_SET", name, 100u))
        println(GetLastError())
        val copied = lstrcpyW(name, "copied")
        println(copied?.toKStringFromUtf16())
    }
    val source = ByteArray(10000) { (it % 7).toByte() }
    val target = ByteArray(20000)
    memScoped {
        val size = alloc<uLongVar>()
        size.value = target.size.convert()
        val status = source.usePinned { s -> target.usePinned { t ->
            compress(t.addressOf(0).reinterpret(), size.ptr, s.addressOf(0).reinterpret(), source.size.convert())
        } }
        println("$status ${size.value}")
        val back = ByteArray(10000)
        val full = alloc<uLongVar>()
        full.value = back.size.convert()
        println(uncompress(back.refTo(0).getPointer(this).reinterpret(), full.ptr, target.refTo(0).getPointer(this).reinterpret(), size.value))
        println(full.value)
    }
    println(zlibVersion()?.toKString())
    val callback = staticCFunction { handle: HWND?, data: LPARAM -> data.toCPointer<IntVar>()!!.pointed.value++; TRUE }
    memScoped {
        val count = alloc<IntVar>()
        println(EnumWindows(callback, count.ptr.toLong()))
        println(count.value > 0)
    }
}
