package gg.sona.sora.codegen

import gg.sona.sora.mir.MirModule
import java.lang.foreign.Arena
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class NativeCodegenTest {
    private val codegen = NativeCodegen(Path.of(System.getProperty("sora.native.dir")))

    @Test
    fun emitsObjectsForEveryTarget() {
        for (target in Target.entries) {
            for (level in OptimizationLevel.entries) {
                assertTrue(codegen.compile(SampleModules.callLoop(), CompileOptions(target, level)).size > 100, "$target $level")
            }
        }
    }

    @Test
    fun keepsReferencesInRegistersAcrossCalls() {
        for (target in Target.entries) {
            val assembly = assembly(SampleModules.callLoop(), target)
            val loop = LOOP.find(assembly)?.value ?: fail("$target: no loop in\n$assembly")
            assertContains(loop, "slow")
            assertFalse(STACK_ACCESS.containsMatchIn(loop), "$target\n$loop")
        }
    }

    @Test
    fun readsUnchangingFieldsOnce() {
        val load = Regex("load i64, ptr addrspace\\(1\\)")
        fun loads(stability: Int) = load.findAll(ir(SampleModules.rereadField(stability))).count()
        assertEquals(listOf(2, 1, 1), listOf(loads(0), loads(1), loads(2)))
        assertTrue(Regex("add i64 .*%1").containsMatchIn(ir(SampleModules.rereadField(2, isStored = true))))
        assertEquals(2, load.findAll(ir(SampleModules.rereadField(2, callee = "sora_end_initialization"))).count())
        assertEquals(1, load.findAll(ir(SampleModules.rereadField(1, callee = "sora_end_initialization"))).count())
    }

    @Test
    fun movesOnlyConstructedFieldsOutOfLoops() {
        val load = Regex("load i64, ptr addrspace\\(1\\)")
        fun isOutside(stability: Int): Boolean = ir(SampleModules.readInLoop(stability)).let { load.find(it)!!.range.first < it.indexOf("phi ") }
        assertEquals(listOf(false, true, false), listOf(isOutside(0), isOutside(1), isOutside(2)))
    }

    @Test
    fun relocatesDecodedReferences() {
        val ir = ir(SampleModules.decodeAfterCall())
        assertContains(ir, "gc-live")
        assertContains(ir, "gc.relocate")
        assertFalse("@sora.decode" in ir)
    }

    @Test
    fun widensCompressedReferencesAcrossSafepoints() {
        val ir = ir(SampleModules.compressedPhiAcrossCall())
        assertContains(ir, "phi ptr addrspace(1)")
        assertContains(ir, "gc.relocate")
        assertFalse("@sora.decode" in ir)
    }

    @Test
    fun survivesMoreLiveReferencesThanRegisters() {
        for (target in Target.entries) {
            for (count in listOf(4, 12, 20, 60)) {
                codegen.compile(SampleModules.manyLiveReferences(count), CompileOptions(target, OptimizationLevel.RELEASE))
            }
        }
    }

    @Test
    fun parallelOutputIsDeterministic() {
        val options = CompileOptions(Target.WINDOWS_X64, OptimizationLevel.RELEASE)
        val expected = codegen.compile(SampleModules.callLoop(), options)
        Executors.newFixedThreadPool(8).use { pool ->
            val results = List(64) { pool.submit<ByteArray> { codegen.compile(SampleModules.callLoop(), options) } }
            for (result in results) assertContentEquals(expected, result.get())
        }
    }

    @Test
    fun unreachableFunctionsAreNotEmpty() {
        assertContains(assembly(SampleModules.unreachable(), Target.LINUX_X64), "ud2")
    }

    @Test
    fun linksForeignFunctionsFromBitcode() {
        Arena.ofConfined().use { arena ->
            val stubs = FileChannel.open(POSIX_STUBS).use { it.map(FileChannel.MapMode.READ_ONLY, 0, it.size(), arena) }
            val ir = codegen.compile(SampleModules.foreignCalls(), IR, listOf(stubs)).decodeToString()
            assertContains(ir, "@strlen")
            assertContains(ir, "@__mingw_vfprintf")
            assertFalse(Regex("declare .*knifunptr").containsMatchIn(ir), ir)
        }
        val direct = codegen.compile(SampleModules.foreignCalls(), IR).decodeToString()
        assertContains(direct, Regex("declare .*knifunptr"))
    }

    @Test
    fun keepsTheFrameWhileReturningFromForeignCode() {
        val ir = ir(SampleModules.foreignCalls())
        assertContains(ir, "notail call void @sora_return()")
        assertFalse(Regex("""(?<!no)tail call void @sora_return""").containsMatchIn(ir))
    }

    @Test
    fun keepsEqualTypesApart() {
        val ir = ir(SampleModules.equalTypes())
        assertContains(ir, Regex("""@"type:first.*" = """))
        assertContains(ir, Regex("""@"type:second.*" = """))
    }

    @Test
    fun replacesObjectsThatStayLocal() {
        val local = ir(SampleModules.objects(escapes = false))
        assertFalse("sora_allocate" in local)
        assertContains(local, "ret i64 %1")
        assertContains(ir(SampleModules.objects(escapes = true)), "sora_allocate")
    }

    @Test
    fun replacesObjectsCreatedInBranches() = assertFalse("sora_allocate" in ir(SampleModules.branchedObjects()))

    @Test
    fun createsObjectsWhereTheyEscape() {
        val code = ir(BarrierModules.rareEscape())
        val allocation = code.indexOf("@sora_allocate")
        assertTrue(code.indexOf("icmp eq i64 %1, 0") in 0..<allocation, code)
        assertTrue(allocation < code.indexOf("load atomic i32"), code)
    }

    @Test
    fun createsFramesOnlyForSuspensions() {
        for (module in listOf(FrameModules.rarelySuspending(), FrameModules.sometimesPassed())) {
            val code = ir(module)
            val body = code.substringAfter("i64 @run(").substringBefore("\n}")
            val entry = body.substringBefore("\n\n")
            assertFalse("@getter" in entry || "@sora_thread" in entry, code)
            assertContains(code, "@sora_allocate")
            assertContains(code, "@resume(")
            assertContains(code, Regex("""mul i64 %\d+, 77"""))
            assertTrue(body.lastIndexOf("@getter") in 0..<body.indexOf("@sora_allocate"), code)
        }
    }

    @Test
    fun keepsOneContinuationWhenFramesAlwaysEscape() {
        val code = ir(FrameModules.alwaysSuspending())
        assertContains(code, "@sora_allocate")
        assertContains(code, "@resume(")
        assertFalse(", 77" in code, code)
    }

    @Test
    fun readsTheContextWithoutTheFrame() {
        val code = ir(FrameModules.readingContext())
        assertContains(code, "@getter")
        assertFalse("sora_allocate" in code, code)
    }

    @Test
    fun keepsAllocationsOutOfOpenBarriers() {
        val code = ir(BarrierModules.storeAfterBranches())
        val body = code.substringAfter("define").substringBefore("\n}")
        assertFalse("@sora_allocate" in body.substringAfterLast("@sora_remember"), code)
    }

    @Test
    fun joinsScalarOperations() = assertContains(ir(SampleModules.fourSums()), "fadd <4 x float>")

    @Test
    fun choosesConstantsFromTables() {
        for (target in Target.entries) codegen.compile(SampleModules.chosenConstants(), CompileOptions(target, OptimizationLevel.RELEASE))
        assertContains(ir(SampleModules.chosenConstants()), "@switch.table.chosen")
    }

    private fun assembly(module: MirModule, target: Target): String =
        codegen.compile(module, CompileOptions(target, OptimizationLevel.RELEASE, OutputKind.ASSEMBLY)).decodeToString()

    private fun ir(module: MirModule): String =
        codegen.compile(module, IR).decodeToString()

    private companion object {
        val IR = CompileOptions(Target.WINDOWS_X64, OptimizationLevel.RELEASE, OutputKind.IR)
        val POSIX_STUBS: Path = Path.of(
            System.getProperty("user.home"),
            ".konan/kotlin-native-prebuilt-windows-x86_64-2.4.21/klib/platform/mingw_x64",
            "org.jetbrains.kotlin.native.platform.posix/default/targets/mingw_x64/native/cstubs.bc",
        )
        val LOOP = Regex("""(L?BB\d+_\d+):(?:(?!BB\d+_\d+:)[\s\S])*?(?:j\w+|b\.\w+)\s+\.?\1""")
        val STACK_ACCESS = Regex("""\(%[re][sb]p\)|\[(?:sp|x29)""")
    }
}
