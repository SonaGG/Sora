package gg.sona.sora.programs

import kotlin.math.sqrt

internal fun nbody(): Long {
    val bodies = Array(5) { index ->
        val p = index + 1.0
        Body(p, p * 0.5, -p, 0.1 * p, -0.05 * p, 0.02 * p, 1.0 / p)
    }
    repeat(200_000) { advance(bodies, 0.001) }
    var sum = 0.0
    for (body in bodies) sum += body.x + body.y + body.z
    return sum.toRawBits()
}

private fun advance(bodies: Array<Body>, step: Double) {
    for (index in bodies.indices) {
        val first = bodies[index]
        for (other in index + 1 until bodies.size) {
            val second = bodies[other]
            val x = first.x - second.x
            val y = first.y - second.y
            val z = first.z - second.z
            val squared = x * x + y * y + z * z + 0.01
            val magnitude = step / (squared * sqrt(squared))
            first.velocityX -= x * second.mass * magnitude
            first.velocityY -= y * second.mass * magnitude
            first.velocityZ -= z * second.mass * magnitude
            second.velocityX += x * first.mass * magnitude
            second.velocityY += y * first.mass * magnitude
            second.velocityZ += z * first.mass * magnitude
        }
    }
    for (body in bodies) {
        body.x += step * body.velocityX
        body.y += step * body.velocityY
        body.z += step * body.velocityZ
    }
}
