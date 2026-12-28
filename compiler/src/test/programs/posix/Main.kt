@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package posix

import kotlinx.cinterop.*
import platform.posix.*

fun compare(a: COpaquePointer?, b: COpaquePointer?): Int = a!!.reinterpret<IntVar>().pointed.value.compareTo(b!!.reinterpret<IntVar>().pointed.value)

fun main() {
    println(strlen("hello"))
    println(strlen("caf\u00e9 \u4f60"))
    printf("%s %d %.3f %lld %c\n", "text", 42, 3.25, 1L shl 40, 'x'.code)
    fflush(stdout)
    println(abs(-7))
    println(pow(2.0, 10.0))
    println(getenv("SORA_NOT_SET")?.toKString())
    println(getenv("SystemRoot")?.toKString()?.isNotEmpty())
    val values = intArrayOf(5, 3, 9, -1, 7)
    values.usePinned { qsort(it.addressOf(0), values.size.convert(), sizeOf<IntVar>().convert(), staticCFunction(::compare)) }
    println(values.joinToString())
    println(div(17, 5).useContents { "$quot $rem" })
    println(ldiv(-17, 5).useContents { "$quot $rem" })
    memScoped {
        val time = alloc<tm>()
        time.tm_year = 100
        time.tm_mon = 5
        time.tm_mday = 12
        time.tm_hour = 3
        println("${time.tm_year} ${time.tm_mon} ${time.tm_mday}")
        val buffer = allocArray<ByteVar>(64)
        strftime(buffer, 64u, "%Y-%m-%d %H", time.ptr)
        println(buffer.toKString())
        sprintf(buffer, "%05d|%s|%x", 42, "sora", 255u)
        println(buffer.toKString())
        println(sscanf("12 34", "%d", time.tm_sec.let { alloc<IntVar>().ptr }))
        val end = alloc<CPointerVar<ByteVar>>()
        println(strtol("123abc", end.ptr.reinterpret(), 10))
    }
    set_posix_errno(ENOENT)
    println(errno)
    println(EINTR)
    val length = ::strlen
    println(length("reference"))
    val file = fopen("sora-posix.txt", "w")
    fputs("line one\nline two\n", file)
    fclose(file)
    val input = fopen("sora-posix.txt", "r")
    memScoped {
        val buffer = allocArray<ByteVar>(100)
        while (fgets(buffer, 100, input) != null) print(buffer.toKString())
        val info = alloc<stat>()
        println(stat("sora-posix.txt", info.ptr))
        println(info.st_size)
    }
    fclose(input)
    println(remove("sora-posix.txt"))
}
