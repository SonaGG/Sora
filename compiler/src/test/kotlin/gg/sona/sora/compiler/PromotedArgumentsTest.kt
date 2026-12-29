package gg.sona.sora.compiler

import gg.sona.sora.codegen.Target
import gg.sona.sora.interop.InteropCache
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.mir.MirType
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class PromotedArgumentsTest {
    private val module by lazy {
        val pool = KlibPool(InteropCache(InteropCache.defaultDirectory))
        val klibs = listOf(
            Path.of(System.getProperty("sora.test.programs"), Target.WINDOWS_X64.klibName, "programs.klib"),
            Path.of(System.getProperty("sora.test.stdlib")),
        )
        ProgramLowering(klibs.map { pool.open(it).library() }).lower("promotion/main")
    }

    @Test
    fun readObjectsArriveAsFields() {
        for (name in listOf("area", "measured", "descend", "ping", "pong")) assertEquals(listOf(MirType.I32, MirType.I32, MirType.I32), types(name), name)
        assertEquals(listOf(MirType.F64, MirType.I1, MirType.I8, MirType.I32), types("widthOf"))
    }

    @Test
    fun otherObjectsArriveWhole() {
        for (name in listOf("late", "gentle", "keeps", "refuse", "expecting", "trusting", "tagged", "rounded", "volume", "onlySlabs", "widest")) {
            assertEquals(MirType.REF, types(name).first(), name)
        }
        assertEquals(listOf(MirType.REF, MirType.REF), types("isSame").take(2))
        assertEquals(listOf(MirType.REF, MirType.REF), types("turn"))
    }

    private fun types(name: String): List<MirType> = module.functions.first { it.name == "promotion/$name" }.parameterTypes
}
