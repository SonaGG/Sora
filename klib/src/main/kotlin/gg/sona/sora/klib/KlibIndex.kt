package gg.sona.sora.klib

class KlibIndex private constructor(private val component: IrComponent, declarationCount: Int) {
    private val lows = LongArray(declarationCount)
    private val highs = LongArray(declarationCount)
    private val fileIndexes = IntArray(declarationCount)
    private val positions = IntArray(declarationCount)
    private val buckets = IntArray(Integer.highestOneBit(maxOf(declarationCount, 1)) * 4)

    var size = 0
        private set

    var publicCount = 0
        private set

    var duplicateCount = 0
        private set

    fun find(signature: SignatureHasher): Int = find(signature.low, signature.high)

    fun find(signature: Fingerprint): Int = find(signature.low, signature.high)

    fun find(low: Long, high: Long): Int {
        var bucket = low.toInt() and buckets.lastIndex
        while (true) {
            val entry = buckets[bucket] - 1
            if (entry == NOT_FOUND || lows[entry] == low && highs[entry] == high) return entry
            bucket = bucket + 1 and buckets.lastIndex
        }
    }

    fun fingerprint(entry: Int): Fingerprint = Fingerprint(lows[entry], highs[entry])

    fun file(entry: Int): IrFile = component.file(fileIndexes[entry])

    fun position(entry: Int): Int = positions[entry]

    fun decode(entry: Int, decoder: IrDecoder): Int = file(entry).declaration(position(entry), decoder)

    private fun add(hasher: SignatureHasher, file: Int, position: Int) {
        var bucket = hasher.low.toInt() and buckets.lastIndex
        while (buckets[bucket] != 0) {
            val entry = buckets[bucket] - 1
            if (lows[entry] == hasher.low && highs[entry] == hasher.high) {
                duplicateCount++
                return
            }
            bucket = bucket + 1 and buckets.lastIndex
        }
        lows[size] = hasher.low
        highs[size] = hasher.high
        fileIndexes[size] = file
        positions[size] = position
        if (hasher.isPublic) publicCount++
        buckets[bucket] = ++size
    }

    companion object {
        const val NOT_FOUND = -1

        fun build(component: IrComponent): KlibIndex {
            var count = 0
            for (file in 0..<component.fileCount) count += component.file(file).declarationCount
            val index = KlibIndex(component, count)
            val hasher = SignatureHasher()
            for (fileIndex in 0..<component.fileCount) {
                val file = component.file(fileIndex)
                for (position in 0..<file.declarationCount) {
                    hasher.hash(file, file.declarationId(position))
                    index.add(hasher, fileIndex, position)
                }
            }
            return index
        }
    }
}
