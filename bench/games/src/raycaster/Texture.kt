package gg.sona.sora.games.raycaster

class Texture(paint: (Int, Int) -> Color) {
    private val texels = IntArray(SIZE * SIZE) { paint(it % SIZE, it / SIZE).packed }

    operator fun get(x: Int, y: Int) = Color(texels[(y and SIZE - 1) * SIZE + (x and SIZE - 1)])

    companion object {
        const val SIZE = 64
    }
}
