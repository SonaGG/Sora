package gg.sona.sora.klib

internal class ReferenceWrappers(private val firstBody: Int, private val firstSymbol: Int) {
    private val wrappers = ArrayList<ReferenceWrapper>()
    private val bodies = HashMap<Pair<Int, Int>, Int>()

    @Synchronized
    fun add(origin: Int, ordinal: Int, create: (String, Int) -> ReferenceWrapper): Int = firstBody + bodies.getOrPut(origin to ordinal) {
        wrappers.add(create("local#$origin#$ordinal", firstSymbol + wrappers.size * SYMBOLS_PER_WRAPPER))
        wrappers.lastIndex
    }

    @Synchronized
    fun ofBody(body: Int): ReferenceWrapper = wrappers[body - firstBody]

    @Synchronized
    fun name(symbol: Int): String = wrappers[(symbol - firstSymbol) / SYMBOLS_PER_WRAPPER].name(symbol)

    companion object {
        const val SYMBOLS_PER_WRAPPER = 257
    }
}
