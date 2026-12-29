package prebuilt

data class Vector(val x: Float, val y: Float) {
    companion object {
        val ZERO = Vector(0f, 0f)
        val ORIGIN = Vector(0f, 0f)
        val UNIT = Vector(1f, -1f)
    }
}
