package gg.sona.sora.compiler

import gg.sona.sora.codegen.Target
import gg.sona.sora.interop.InteropCache
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.mir.MirOp
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StaticInitializationTest {
    private val module by lazy {
        val pool = KlibPool(InteropCache(InteropCache.defaultDirectory))
        val klibs = listOf(
            Path.of(System.getProperty("sora.test.programs"), Target.WINDOWS_X64.klibName, "programs.klib"),
            Path.of(System.getProperty("sora.test.stdlib")),
        )
        ProgramLowering(klibs.map { pool.open(it).library() }).lower("evaluated/main")
    }

    @Test
    fun independentObjectsAreReady() {
        for (name in listOf("Tile", "Tables", "Registry", "Point.Companion")) assertFalse(isChecked(name), name)
    }

    @Test
    fun observableInitializersStillRun() {
        for (name in listOf("Dependent", "Changing", "Loud", "First", "Failing")) assertTrue(isChecked(name), name)
    }

    private fun isChecked(name: String): Boolean {
        val flag = module.globals.indexOfFirst { it.name == "initialized:evaluated/$name" }
        assertTrue(flag >= 0, name)
        return module.functions.any { function ->
            (0..<function.heads.size).any { function.op(it) == MirOp.LOAD && function.op(function.first[it]) == MirOp.GLOBAL_ADDRESS && function.first[function.first[it]] == flag }
        }
    }
}
