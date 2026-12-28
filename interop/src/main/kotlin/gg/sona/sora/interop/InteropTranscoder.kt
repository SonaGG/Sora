package gg.sona.sora.interop

import gg.sona.sora.klib.Klib
import java.nio.file.Files
import java.nio.file.Path

object InteropTranscoder {
    fun transcode(klib: Klib, output: Path) {
        val fragments = klib.list(METADATA).filter { it.endsWith(".knm") }.map { path ->
            MetadataFragment(path, checkNotNull(klib.content("$METADATA/$path")))
        }
        val owners = HashMap<ClassName, MetadataFragment>()
        for (fragment in fragments) for (name in fragment.classes) owners[name] = fragment
        val files = fragments.filterNot(MetadataFragment::isEmpty).parallelStream()
            .map { fragment -> FileEncoder(fragment) { owners[it]?.readClass(it) }.encode() }
            .toList()
        Files.createDirectories(output)
        TableFile.write(output.resolve("files.knf"), files.map(EncodedFile::header))
        TableFile.write(output.resolve("irDeclarations.knd"), files.map(EncodedFile::declarations))
        TableFile.write(output.resolve("bodies.knb"), files.map(EncodedFile::bodies))
        TableFile.write(output.resolve("types.knt"), files.map(EncodedFile::types))
        TableFile.write(output.resolve("signatures.knt"), files.map(EncodedFile::signatures))
        TableFile.write(output.resolve("strings.knt"), files.map(EncodedFile::strings))
    }

    private const val METADATA = "linkdata"
}
