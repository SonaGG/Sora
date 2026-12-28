package gg.sona.sora.interop

import gg.sona.sora.klib.IrComponent
import gg.sona.sora.klib.Klib
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformSignatureTest {
    @Test
    fun matchesTheStockSignatures(@TempDir directory: Path) {
        val paths = PlatformKlibs.all()
        assumeTrue(paths.isNotEmpty(), "Kotlin/Native 2.4.21 platform klibs are not installed")
        val actual = paths.associate { path ->
            val signatures = SignatureList(component(path, directory))
            path.name.substringAfterLast('.') to "${signatures.lines.size} ${signatures.digest}"
        }
        val expected = checkNotNull(javaClass.getResource("platform-signatures.txt")).readText().trim().lines()
            .associate { it.substringBefore(' ') to it.substringAfter(' ') }
        assertEquals(expected, actual)
    }

    @Test
    fun decodesEveryDeclarationAndResolvesExternalReferences(@TempDir directory: Path) {
        val paths = PlatformKlibs.all()
        assumeTrue(paths.isNotEmpty(), "Kotlin/Native 2.4.21 platform klibs are not installed")
        val known = Klib.open(PlatformKlibs.standardLibrary).use { klib -> externalSignatures(checkNotNull(klib.ir)) }
        for (path in paths) {
            val component = component(path, directory)
            for (index in 0..<component.fileCount) {
                val file = component.file(index)
                val text = IrText(file)
                for (position in 0..<file.declarationCount) text.declaration(position)
                assertEquals(file.bodyCount, text.bodyCount, "Bodies of ${path.name}")
            }
            val missing = externalSignatures(component) - known
            assertEquals(emptyList(), missing.filterNot { it.substringBefore('/') in FORWARD_DECLARATIONS }, path.name)
        }
    }

    private fun component(path: Path, directory: Path): IrComponent = Klib.open(path).use { klib ->
        val output = directory.resolve(path.name)
        InteropTranscoder.transcode(klib, output)
        IrComponent.open(output)
    }

    private fun externalSignatures(component: IrComponent): Set<String> = buildSet {
        for (index in 0..<component.fileCount) {
            val text = SignatureText(component.file(index))
            for (signature in 0..<component.file(index).signatureCount) text.of(signature).takeIf { it.endsWith("[0]") }?.let(::add)
        }
    }

    private companion object {
        val FORWARD_DECLARATIONS = setOf("cnames.structs", "objcnames.classes", "objcnames.protocols")
    }
}
