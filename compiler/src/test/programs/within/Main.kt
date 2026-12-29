package within

fun isWithin(value: ULong, from: UInt, to: UInt) = value in from..to

fun isWithin(value: ULong, from: ULong, to: ULong) = value in from..to

fun checkRanges(): String {
    if (!isWithin(2_200_000_000L.toULong(), 2_000_000_000L.toUInt(), 2_400_000_000L.toUInt())) throw AssertionError()
    if (!isWithin(200.toULong(), 10.toULong(), 255.toULong())) throw AssertionError()
    return "Within"
}

fun main() {
    println(checkRanges())
}
