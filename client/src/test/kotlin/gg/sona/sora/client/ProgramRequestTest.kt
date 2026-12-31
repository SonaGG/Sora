package gg.sona.sora.client

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ProgramRequestTest {
    private val program = listOf("-target", "mingw_x64", "-produce", "program", "-output", "app.exe")

    @Test
    fun takesProgramsForSupportedTargets() {
        assertNotNull(ProgramRequest.of(program + "-Xinclude=main.klib"))
        assertNull(ProgramRequest.of(listOf("-target", "ios_arm64", "-produce", "program", "-Xinclude=main.klib")))
        assertNull(ProgramRequest.of(listOf("-target", "mingw_x64", "-produce", "library", "main.kt")))
        assertNotNull(ProgramRequest.of(listOf("-target", "linux_x64", "main.kt")))
        assertNotNull(ProgramRequest.of(listOf("-target", "linux_arm64", "main.kt")))
        assertNotNull(ProgramRequest.of(listOf("-target", "macos_arm64", "main.kt")))
        assertNotNull(ProgramRequest.of(listOf("-target", "macos_x64", "main.kt")))
    }

    @Test
    fun leavesNativeLinkingToTheStockCompiler() {
        assertNull(ProgramRequest.of(program + listOf("-Xinclude=main.klib", "-Xbinary=sanitizer=address")))
        assertNotNull(ProgramRequest.of(program + listOf("-Xinclude=main.klib", "-Xbinary=gc=cms")))
    }

    @Test
    fun keepsIncludedBinariesForTheProgram() {
        val request = assertNotNull(ProgramRequest.of(program + listOf("main.kt", "-include-binary", "native.a", "-native-library", "native.bc")))
        val library = File("temporary.klib")
        assertContentEquals(arrayOf("-target", "mingw_x64", "-produce", "library", "-output", library.path), request.libraryArguments(library).filter { it != "main.kt" }.toTypedArray())
        assertEquals(listOf("native.a", "native.bc"), request.programArguments(library).filter { it.startsWith("native") })
    }

    @Test
    fun acceptsTuningOfTheStockBackend() {
        val tuning = "-Xoverride-konan-properties=llvmInlineThreshold=600;llvmInlineThreshold.mingw_x64=600;targetCpu.mingw_x64=x86-64-v3"
        assertNotNull(ProgramRequest.of(program + listOf("-Xinclude=main.klib", tuning)))
        assertNotNull(ProgramRequest.of(program + listOf("-Xinclude=main.klib", "$tuning;linkerKonanFlags.linux_x64=-ldl -lm")))
        assertNull(ProgramRequest.of(program + listOf("-Xinclude=main.klib", "$tuning;linker.mingw_x64=other")))
    }

    @Test
    fun namesTheOptionThatNeedsTheStockCompiler() {
        assertEquals("-Xbinary=sanitizer=address", ProgramRequest.obstacle(program + listOf("-Xinclude=main.klib", "-Xbinary=sanitizer=address")))
        assertNull(ProgramRequest.obstacle(program + "-Xinclude=main.klib"))
        assertEquals("-produce static", ProgramRequest.obstacle(listOf("-target", "mingw_x64", "-produce", "static", "-Xinclude=main.klib")))
        assertEquals("-produce static", ProgramRequest.obstacle(listOf("-target", "linux_x64", "-produce", "static", "-Xinclude=main.klib")))
    }

    @Test
    fun sharedLibrariesAreAccepted() {
        assertNotNull(ProgramRequest.of(listOf("-target", "mingw_x64", "-produce", "dynamic", "-Xinclude=main.klib")))
        assertNotNull(ProgramRequest.of(listOf("-target", "linux_x64", "-produce", "dynamic", "-Xinclude=main.klib")))
        assertNotNull(ProgramRequest.of(listOf("-target", "macos_arm64", "-produce", "dynamic", "-Xinclude=main.klib")))
        assertEquals("-produce static", ProgramRequest.obstacle(listOf("-target", "macos_arm64", "-produce", "static", "-Xinclude=main.klib")))
        assertNull(ProgramRequest.obstacle(listOf("-target", "mingw_x64", "-produce", "library", "-include-binary", "native.a", "main.kt")))
    }

    @Test
    fun splitsSourceCompilationIntoLibraryAndProgram() {
        val request = assertNotNull(ProgramRequest.of(program + listOf("main.kt", "-library", "a.klib", "-opt", "-entry", "main")))
        val library = File("temporary.klib")
        assertContentEquals(
            arrayOf("-target", "mingw_x64", "main.kt", "-library", "a.klib", "-produce", "library", "-output", "temporary.klib"),
            request.libraryArguments(library),
        )
        assertEquals(program + listOf("-library", "a.klib", "-opt", "-entry", "main", "-Xinclude=temporary.klib"), request.programArguments(library))
    }
}
