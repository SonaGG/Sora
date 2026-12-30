package gg.sona.sora.compiler

import gg.sona.sora.codegen.Target
import gg.sona.sora.interop.InteropCache
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class FlatteningTest {
    private val module by lazy { lower("flat/main") }

    private fun lower(entry: String): MirModule {
        val pool = KlibPool(InteropCache(InteropCache.defaultDirectory))
        val klibs = listOf(
            Path.of(System.getProperty("sora.test.programs"), Target.host.klibName, "programs.klib"),
            Path.of(System.getProperty("sora.test.stdlib")),
        )
        return ProgramLowering(klibs.map { pool.open(it).library() }).lower(entry)
    }

    @Test
    fun smallObjectsLieInTheirHolders() {
        for (name in listOf("Body.speed", "Body.start", "Runner.label", "Shape.edge", "Shape.label", "Machine.flags", "Machine.tag", "Mirror.twin")) {
            assertEquals(MirType.TUPLE, getter(name), name)
        }
    }

    @Test
    fun otherObjectsStayWhole() {
        val names = listOf(
            "ComparedHolder.compared", "HashedHolder.hashed", "NamedHolder.named", "WeakHolder.weak", "StrictHolder.strict", "SharedHolder.shared", "OptionalHolder.optional",
            "LeakyHolder.leaky", "ChainHolder.chain", "SizedHolder.sized", "CounterHolder.counter", "WideHolder.wide",
        )
        for (name in names) assertEquals(MirType.REF, getter(name), name)
    }

    @Test
    fun changingObjectsAreWrittenAtOnce() {
        for (name in listOf("Body.speed", "Mirror.twin")) {
            val setter = module.functions.first { it.name == "flat/$name.<set-${name.substringAfter('.')}>" }
            val stores = (0..<setter.heads.size).filter { setter.op(it) == MirOp.STORE }
            assertEquals(MirType.I64, setter.type(setter.second[stores.single()]), name)
            assertEquals(MemoryFlag.UNDIVIDED, setter.detail(stores.single()) and MemoryFlag.UNDIVIDED, name)
        }
    }

    @Test
    fun objectsSharedByThreadsLieInTheirHolders() = assertEquals(MirType.TUPLE, getter("Cell.pair", lower("tearing/main"), "tearing"))

    private fun getter(name: String, module: MirModule = this.module, prefix: String = "flat"): MirType =
        module.functions.first { it.name == "$prefix/$name.<get-${name.substringAfter('.')}>" }.returnType
}
