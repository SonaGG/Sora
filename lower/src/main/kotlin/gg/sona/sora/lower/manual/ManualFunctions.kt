package gg.sona.sora.lower.manual

import gg.sona.sora.klib.Modality
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.Signature
import gg.sona.sora.mir.FunctionFlag

internal class ManualFunctions(private val program: ProgramLowering) {
    private val bodies = HashMap<Declaration, Int>()
    private val permanent = HashSet<Int>()

    fun isPermanent(function: Int): Boolean = function in permanent

    fun keepApart(function: Int) {
        permanent += function
        program.module.functions[function].add(FunctionFlag.NO_INLINE)
    }

    fun complete(declaration: Declaration, signature: Signature, body: Int): Int {
        val storage = program.manual ?: return body
        if (storage.isPermanent(declaration)) keepApart(body)
        if (!storage.isReleasedBy(declaration)) return body
        bodies[declaration] = body
        val owner = checkNotNull(declaration.owner)
        val size = if (owner.classFlags.modality == Modality.FINAL) program.shapes.of(owner).layout.instanceSize else 0
        return program.lowered("release:${declaration.name}", signature, declaration.scope) { thunks.release(body, signature, size) }
    }

    fun bodyOf(declaration: Declaration): Int? {
        if (program.manual?.isReleasedBy(declaration) != true) return null
        program.function(declaration)
        return bodies.getValue(declaration)
    }
}
