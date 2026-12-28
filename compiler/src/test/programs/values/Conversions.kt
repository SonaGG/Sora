package values

fun convert(values: DoubleArray) {
    for (value in values) {
        println("${value.toInt()} ${value.toLong()} ${value.toFloat()} ${value.toFloat().toInt()} ${value.toInt().toByte()} ${value.toUInt()}")
    }
}
