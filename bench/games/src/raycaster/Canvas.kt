package gg.sona.sora.games.raycaster

import gg.sona.sora.games.common.Checksum

class Canvas(val width: Int, val height: Int) {
    val pixels = IntArray(width * height)

    operator fun set(x: Int, y: Int, color: Int) {
        pixels[y * width + x] = color
    }

    fun fill(left: Int, top: Int, width: Int, height: Int, color: Int) {
        for (y in top until top + height) pixels.fill(color, y * this.width + left, y * this.width + left + width)
    }

    fun addTo(checksum: Checksum) = pixels.forEach(checksum::add)
}
