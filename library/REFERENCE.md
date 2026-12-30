# Reference

Every public declaration of `sora-library`. The [guide](README.md) explains the ideas behind them.

- [Memory](#memory): `NoAllocation`, `YoungCollections`
- [Flat storage](#flat-storage): `FlatArray`, `FlatList`
- [Inlining](#inlining): `ForceInline`, `NeverInline`
- [Ownership](#ownership): `Owned`, `Borrowed`, `Exclusive`, `Consumes`, `Send`, `Sync`, `Trusted`
- [Sharing](#sharing): `Arc`, `Weak`, `Mutex`
- [Jobs](#jobs): `parallel`, `parallelFor`, `parallelRanges`, `parallelFill`, `parallelism`
- [Native memory](#native-memory): `NativeBuffer`, `Slice`

Everything is in the package `gg.sona.sora`, except `YoungCollections` in `gg.sona.sora.runtime`.

Functions that take an index throw an `IndexOutOfBoundsException` when it is outside, in every build. Ranges include `from` and
leave out `to`.

## Memory

### `@NoAllocation`

On functions, getters and setters. Release builds fail when the function, or anything it calls, allocates on the managed heap.

```kotlin
@NoAllocation
fun length(v: Vec3): Float = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
```

See the [guide](README.md#noallocation) for what counts as an allocation.

### `YoungCollections`

An object with counters and controls for the short collections of new objects. All counters start at zero with the program.

| Member | Type | Meaning |
| --- | --- | --- |
| `isSupported` | `Boolean` | `true` when Sora compiled the program. Otherwise the counters stay at zero and the functions do nothing |
| `count` | `Long` | Number of young collections |
| `totalPauseNanoseconds` | `Long` | Time that all of them stopped the program |
| `longestPauseNanoseconds` | `Long` | The longest of them |
| `allocatedBytes` | `Long` | Bytes allocated by all threads, up to 32 KB behind for each other thread |
| `survivingBytes` | `Long` | Bytes that were still in use when their first collection ended |
| `collect()` | `Unit` | Runs a young collection now |
| `reserve(bytes: Long)` | `Unit` | Sets how much the program can allocate between two collections at least. The largest value is 64 MB |

```kotlin
YoungCollections.reserve(16L * 1024 * 1024)
while (isRunning) {
    drawFrame()
    showFrame()
    YoungCollections.collect()
}
```

Reserve more than one frame allocates. Then collections only happen at the end of a frame.

## Flat storage

`T` must be known where the functions are called, so your own generic functions need `inline` and `reified`.

### `FlatArray<T>`

An array of fixed size with its elements one after the other in memory.

| Declaration | Meaning |
| --- | --- |
| `FlatArray(size) { index -> value }` | Creates an array. A negative size throws an `IllegalArgumentException` |
| `size`, `indices` | Number of elements and the range of their indices |
| `array[index]`, `array[index] = value` | Reads or writes a whole element |
| `update(index) { old -> new }` | Replaces one element with a value made from it |
| `fill(value, from = 0, to = size)` | Writes the same value to a range |
| `forEach { value -> }`, `forEachIndexed { index, value -> }` | Visits every element in order |
| `copyInto(target, at = 0, from = 0, to = size)` | Copies a range to position `at` of `target` and returns `target`. Both can be the same array. A negative position or a range that ends before it starts throws an `IllegalArgumentException` |
| `copyOf()` | A new array with the same elements |
| `toList()` | A new `List` with the elements as objects |

```kotlin
val positions = FlatArray(1000) { Vec3(it.toFloat(), 0f, 0f) }
positions.update(3) { it.copy(y = 1f) }
```

### `FlatList<T>`

A list that grows, stored like a `FlatArray`. It is not a `kotlin.collections.List`, because that interface needs objects.

| Declaration | Meaning |
| --- | --- |
| `FlatList<T>(capacity = 0)` | Creates an empty list with room for `capacity` elements |
| `size`, `isEmpty` | Number of elements, and whether there are none |
| `list[index]`, `list[index] = value` | Reads or writes an element below `size` |
| `add(value)`, `list += value` | Appends an element. The room doubles when it is used up |
| `reserve(capacity)` | Makes room for at least `capacity` elements in total |
| `removeLast()` | Removes and returns the last element. An empty list throws an `IndexOutOfBoundsException` |
| `removeAt(index)` | Removes and returns an element and moves the later ones forward |
| `swapRemove(index)` | Removes and returns an element and puts the last one in its place. Fast, but changes the order |
| `removeAll { value -> isRemoved }` | Removes every element for which the lambda returns `true` and keeps the order |
| `clear()` | Removes all elements and keeps the room |
| `forEach { value -> }`, `forEachIndexed { index, value -> }` | Visits every element in order |
| `toFlatArray()` | A new array with the elements |

```kotlin
val particles = FlatList<Particle>(capacity = 256)
particles += Particle(position, life = 1f)
particles.removeAll { it.life <= 0f }
```

Adding or removing elements inside `forEach` or `removeAll` is not supported.

## Inlining

| Annotation | On | Meaning |
| --- | --- | --- |
| `@ForceInline` | functions, getters, setters | Copies the function into every caller in release builds. Functions that suspend or call themselves are not inlined, and the build warns about them |
| `@NeverInline` | functions, getters, setters | Keeps the function apart. Useful for rare paths and for reading profiles |

The optimizer already inlines small functions. Use these only after a measurement.

## Ownership

Sora checks code with these annotations in debug and release builds. They change nothing in the program itself.

| Annotation | On | Meaning |
| --- | --- | --- |
| `@Owned` | classes | The value has one owner, which closes it exactly once or passes it on. The class needs a `close()` |
| `@Owned` | functions | The caller owns the result |
| `@Borrowed` | parameters | The function uses the value while it runs and does not keep or close it |
| `@Borrowed` | functions, getters | The result belongs to an argument or to `this` |
| `@Borrowed` | classes | The class holds borrows and can not be stored |
| `@Exclusive` | parameters | A borrow that can change the value. Nothing else can use the value during the call |
| `@Exclusive` | functions, getters | The function changes `this` |
| `@Consumes` | parameters | The function takes the value over |
| `@Consumes` | functions | The function takes `this` over |
| `@Send` | classes, type parameters, parameters | The value can move to another thread |
| `@Sync` | classes, type parameters, parameters | Several threads can use the value at once |
| `@Trusted` | classes, constructors, functions, getters, setters | The body is not checked |

```kotlin
@Owned
class Mesh(private val vertices: NativeBuffer<Vec3>) : AutoCloseable {
    val size: Int get() = vertices.size

    @Exclusive
    fun move(index: Int, by: Vec3) = vertices.update(index) { Vec3(it.x + by.x, it.y + by.y, it.z + by.z) }

    override fun close() = vertices.close()
}
```

The [guide](README.md#rules) has the exact rules, and [what they do not cover](README.md#what-is-not-checked).

## Sharing

### `Arc<T>`

One value with several owners on any thread. `T` must be `Send` and `Sync`. The class is `@Owned`: close every `Arc` once.

| Declaration | Meaning |
| --- | --- |
| `Arc(value)` | Takes the value over, with one owner |
| `value` | The content, as a borrow |
| `clone()` | Adds an owner and returns its `Arc`. One atomic operation, no allocation |
| `close()` | Removes an owner. The last one closes the content if it is `AutoCloseable` |
| `unwrap()` | Removes this owner and returns the content if it was the last one, otherwise `null`. The content is not closed |
| `downgrade()` | Creates a `Weak` |

Using `clone`, `close` or `unwrap` after the last owner closed throws an `IllegalStateException`.

### `Weak<T>`

| Declaration | Meaning |
| --- | --- |
| `upgrade()` | Returns a new `Arc`, or `null` when the content was closed |

Two `Arc` that own each other never close. Use a `Weak` for one direction.

### `Mutex<T>`

A value that one thread uses at a time. `T` must be `Send`. The class is `@Owned`.

| Declaration | Meaning |
| --- | --- |
| `Mutex(value)` | Takes the value over |
| `withLock { value -> result }` | Waits for the lock, runs the lambda and returns its result. The value can not leave the lambda |
| `close()` | Closes the content if it is `AutoCloseable` |

The lock is released when the lambda throws, and the next thread sees the value as the lambda left it. Locking the same
`Mutex` inside its own lambda waits forever.

```kotlin
Mutex(ArrayList<String>()).use { names ->
    parallelFor(0..<10) { index -> names.withLock { it.add("$index") } }
    println(names.withLock { it.size })
}
```

## Jobs

Every function here returns after all of its jobs ended. When jobs fail, it throws the first exception with the others
suppressed. With one processor, everything runs on the calling thread.

| Declaration | Meaning |
| --- | --- |
| `parallelism` | Number of threads that can work at once, including the caller |
| `parallel { job { } }` | Runs different jobs and returns the result of the outer lambda |
| `parallelFor(range, grain = 0) { index -> }` | Runs the lambda once for each index |
| `parallelRanges(range, grain = 0) { first, last -> }` | Runs the lambda for pieces of the range. `last` is included |
| `parallelFill(grain = 0) { index -> value }` | Sets every element of a `ByteArray`, `IntArray`, `LongArray`, `FloatArray`, `DoubleArray`, `Array` or `NativeBuffer` |

`grain` is the number of indices that a thread takes at once. Zero picks about four pieces for each thread. A negative value
throws an `IllegalArgumentException`. Set it when the work for one index is very small: handing over a piece costs around a
microsecond, so a loop that only adds numbers is often faster without threads.

After a failure in `parallelFor`, `parallelRanges` and `parallelFill`, pieces that did not start yet are skipped.

## Native memory

### `NativeBuffer<T>`

An `@Owned` array outside the managed heap. The collector never looks at it, and `close()` frees it at once. The elements are
numbers, `Boolean`, `Char` or value classes of them.

| Declaration | Meaning |
| --- | --- |
| `NativeBuffer(size) { index -> value }` | Creates a buffer. A negative size throws an `IllegalArgumentException`. The memory is freed when the lambda throws |
| `size`, `indices` | Number of elements and the range of their indices. Zero after `close()` |
| `buffer[index]`, `buffer[index] = value` | Reads or writes an element |
| `update(index) { old -> new }` | Replaces one element with a value made from it |
| `fill(value)` | Writes the same value everywhere |
| `forEach { value -> }`, `forEachIndexed { index, value -> }` | Visits every element in order |
| `toList()` | A new `List` with the elements as objects |
| `slice(from = 0, to = size)` | A view for reading |
| `exclusiveSlice(from = 0, to = size)` | A view for writing |
| `parallelSlices(grain = 0) { start, slice -> }` | Gives every job its own slice. `start` is the index of its first element in the buffer |
| `parallelFill(grain = 0) { index -> value }` | Sets every element with several threads |
| `close()` | Frees the memory |

### `Slice<T>`

A `@Borrowed` view of a part of a `NativeBuffer`. It copies nothing, starts at index zero and can not be stored.

It has `size`, `indices`, `get`, `set`, `update`, `fill`, `forEach`, `forEachIndexed`, `toList`, `slice` and
`exclusiveSlice` with the same meaning as above. A range outside throws an `IndexOutOfBoundsException`.

```kotlin
fun sum(@Borrowed values: Slice<Float>): Float {
    var total = 0f
    values.forEach { total += it }
    return total
}

NativeBuffer(100) { it.toFloat() }.use { println(sum(it.slice(10, 20))) }
```
