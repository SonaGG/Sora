package operands

value class Amount(val units: Int) {
    @Suppress("INNER_CLASS_INSIDE_VALUE_CLASS")
    inner class Share(val part: Int) {
        val amount = this@Amount

        val rest get() = units - part
    }
}
