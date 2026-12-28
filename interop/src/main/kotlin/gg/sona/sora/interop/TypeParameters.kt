package gg.sona.sora.interop

import gg.sona.sora.klib.MalformedKlibException
import gg.sona.sora.klib.SymbolKind

internal class TypeParameters(val list: List<TypeParameterMetadata>) {
    lateinit var symbols: LongArray
        private set

    fun declare(signatures: SignatureTable, function: Int) {
        symbols = LongArray(list.size) { Symbols.code(SymbolKind.TYPE_PARAMETER, signatures.typeParameter(function, it)) }
    }

    companion object {
        fun of(list: List<TypeParameterMetadata>): TypeParameters? = if (list.isEmpty()) null else TypeParameters(list)

        fun symbol(parameters: TypeParameters?, id: Int): Long = parameters?.symbols?.get(index(parameters, id)) ?: missing(id)

        fun index(parameters: TypeParameters?, id: Int): Int =
            parameters?.list?.indexOfFirst { it.id == id }?.takeIf { it >= 0 } ?: missing(id)

        private fun missing(id: Int): Nothing = throw MalformedKlibException("Interop type refers to unknown type parameter $id")
    }
}
