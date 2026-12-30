package reference

import gg.sona.sora.*
import gg.sona.sora.runtime.YoungCollections
import kotlin.math.sqrt

@NoAllocation
fun length(v: Vec3): Float = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)

fun draw(@Borrowed texture: Texture) = println(texture.id)

fun sum(@Borrowed values: Slice<Float>): Float {
    var total = 0f
    values.forEach { total += it }
    return total
}

private fun fails(action: () -> Unit): String = try {
    action()
    "fine"
} catch (_: IndexOutOfBoundsException) {
    "outside"
} catch (_: IllegalArgumentException) {
    "refused"
}

private fun flat() {
    val positions = FlatArray(1000) { Vec3(it.toFloat(), 0f, 0f) }
    positions.update(3) { Vec3(it.x, 1f, it.z) }
    println("${positions[3].y} ${length(Vec3(3f, 4f, 0f))} ${positions.indices} ${positions.copyOf().toList().size}")
    positions.copyInto(positions, at = 1, from = 0, to = 5)
    println(positions[4].y)
    println(listOf(fails { positions[1000] }, fails { positions.copyInto(positions, at = -1) }, fails { FlatArray(-1) { 0 } }))
    val particles = FlatList<Particle>(capacity = 256)
    println(fails { particles.removeLast() })
    for (life in 0..5) particles += Particle(positions[life], life - 2f)
    particles.removeAll { it.life <= 0f }
    println("${particles.size} ${particles.swapRemove(0).life} ${particles[0].life} ${particles.removeAt(0).life} ${particles.toFlatArray().size}")
}

private fun shared() {
    val texture = Texture(1)
    texture.use()
    val shared = Arc(texture)
    val second = shared.clone()
    val weak = shared.downgrade()
    draw(second.value)
    second.close()
    weak.upgrade()?.close()
    shared.close()
    println(weak.upgrade()?.close())
    Mutex(ArrayList<String>()).use { names ->
        parallelFor(0..<10) { index -> names.withLock { it.add("$index") } }
        println(names.withLock { it.size })
    }
}

private fun native() {
    NativeBuffer(100) { it.toFloat() }.use { println(sum(it.slice(10, 20))) }
    NativeBuffer(1000) { Vec3(0f, 0f, 0f) }.use { positions ->
        positions[3] = Vec3(1f, 2f, 3f)
        positions.parallelSlices { start, slice ->
            for (index in slice.indices) slice[index] = Vec3((start + index).toFloat(), 0f, 0f)
        }
        println(positions[999].x)
    }
    Mesh(NativeBuffer(4) { Vec3(it.toFloat(), 0f, 0f) }).use {
        it.move(1, Vec3(1f, 0f, 0f))
        println(it.size)
    }
    val roots = FloatArray(1000).also { values -> values.parallelFill { sqrt(it.toFloat()) } }
    println("${roots[400]} ${fails { parallelFor(0..3, grain = -1) {} }} ${parallelism > 0}")
}

fun main() {
    YoungCollections.reserve(16L * 1024 * 1024)
    flat()
    shared()
    native()
    YoungCollections.collect()
}
