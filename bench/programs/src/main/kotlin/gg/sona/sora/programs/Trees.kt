package gg.sona.sora.programs

internal fun trees(): Long {
    val retained = Tree.create(16)
    var sum = 0L
    repeat(64) { sum += Tree.create(14).count() }
    return sum + retained.count()
}
