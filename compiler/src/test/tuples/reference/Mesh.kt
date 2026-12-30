package reference

import gg.sona.sora.Exclusive
import gg.sona.sora.NativeBuffer
import gg.sona.sora.Owned
import gg.sona.sora.update

@Owned
class Mesh(private val vertices: NativeBuffer<Vec3>) : AutoCloseable {
    val size: Int get() = vertices.size

    @Exclusive
    fun move(index: Int, by: Vec3) = vertices.update(index) { Vec3(it.x + by.x, it.y + by.y, it.z + by.z) }

    override fun close() = vertices.close()
}
