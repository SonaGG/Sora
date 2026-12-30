package gg.sona.sora

@Exclusive
@Trusted
public inline fun ByteArray.parallelFill(grain: Int = 0, @Borrowed @Sync crossinline value: (Int) -> Byte): Unit =
    parallelFor(indices, grain) { this[it] = value(it) }

@Exclusive
@Trusted
public inline fun IntArray.parallelFill(grain: Int = 0, @Borrowed @Sync crossinline value: (Int) -> Int): Unit =
    parallelFor(indices, grain) { this[it] = value(it) }

@Exclusive
@Trusted
public inline fun LongArray.parallelFill(grain: Int = 0, @Borrowed @Sync crossinline value: (Int) -> Long): Unit =
    parallelFor(indices, grain) { this[it] = value(it) }

@Exclusive
@Trusted
public inline fun FloatArray.parallelFill(grain: Int = 0, @Borrowed @Sync crossinline value: (Int) -> Float): Unit =
    parallelFor(indices, grain) { this[it] = value(it) }

@Exclusive
@Trusted
public inline fun DoubleArray.parallelFill(grain: Int = 0, @Borrowed @Sync crossinline value: (Int) -> Double): Unit =
    parallelFor(indices, grain) { this[it] = value(it) }

@Exclusive
@Trusted
public inline fun <@Send T> Array<T>.parallelFill(grain: Int = 0, @Borrowed @Sync crossinline value: (Int) -> T): Unit =
    parallelFor(indices, grain) { this[it] = value(it) }
