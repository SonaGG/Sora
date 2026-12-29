package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost
import java.nio.file.Files
import java.nio.file.Path

internal class MachineCode(val name: String, private val instructions: List<String>) {
    val usesWideVectors: Boolean get() = instructions.any(WIDE::containsMatchIn)

    fun replaceWithTrap(executable: Path) {
        val content = Files.readAllBytes(executable)
        val code = instructions.asSequence().flatMap { BYTES.find(it)?.groupValues?.get(1).orEmpty().split(' ', '\t') }
            .filter(String::isNotEmpty).map { it.toInt(HEXADECIMAL).toByte() }.toList().toByteArray()
        val start = (0..content.size - code.size).single { offset -> code.indices.all { content[offset + it] == code[it] } }
        TRAP.copyInto(content, start)
        Files.write(executable, content)
    }

    override fun toString(): String = name

    companion object {
        private const val HEXADECIMAL = 16
        private val TRAP = byteArrayOf(0x0F, 0x0B)
        private val HEADER = Regex("""^[0-9a-f]+ <(.+)>:$""")
        private val BYTES = Regex("""^\s*[0-9a-f]+:\s((?:[0-9a-f]{2}\s)+)""")
        private val WIDE = Regex("""%[yz]mm|\tv[a-z0-9]+\s""")
        private val OBJDUMP = Path.of(System.getProperty("user.home"), ".konan/dependencies/llvm-21-x86_64-windows-dev-150/bin/llvm-objdump.exe")

        fun of(executable: Path): List<MachineCode> {
            val functions = ArrayList<Pair<String, MutableList<String>>>()
            for (line in ProgramHost.WINDOWS.run(OBJDUMP, "-dz", executable.toString()).output.lineSequence()) {
                val header = HEADER.find(line)
                if (header != null) functions.add(header.groupValues[1] to ArrayList()) else functions.lastOrNull()?.second?.add(line)
            }
            return functions.map { (name, instructions) -> MachineCode(name, instructions) }
        }
    }
}
