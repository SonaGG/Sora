# sora-library

Kotlin API for programs that Sora compiles. The library is plain Kotlin Multiplatform code, so the stock Kotlin/Native
compiler and the JVM accept it as well. There the annotations have no effect and the counters stay at zero.

```kotlin
kotlin.sourceSets.commonMain.dependencies {
    implementation("gg.sona:sora-library:<version of the plugin>")
}
```

Every declaration has KDoc, which the IDE shows. This page explains the ideas.

The Gradle plugin `gg.sona.sora` adds the repository for the group `gg.sona`. Without the plugin, or when projects declare
their own repositories, add `https://maven.cloverclient.com/releases` yourself.

## Counters

`gg.sona.sora.runtime.YoungCollections` counts the short collections that `kotlin.native.runtime.GC.lastGCInfo` leaves out.
All values count from the start of the program, and reading them allocates nothing.

| Property | Meaning |
| --- | --- |
| `isSupported` | `true` in programs that Sora compiled |
| `count` | Young collections |
| `totalPauseNanoseconds`, `longestPauseNanoseconds` | Time from the request until the threads run again |
| `allocatedBytes` | Bytes that all threads allocated. Other threads can be up to 32 KB ahead of the value |
| `survivingBytes` | Bytes that young collections kept. Every object counts at most once |

Two functions decide when these collections happen. Neither does anything with other compilers.

| Function | Meaning |
| --- | --- |
| `collect()` | Runs a young collection now, for example after a frame is shown, so that none interrupts the next one |
| `reserve(bytes)` | Lets the program allocate at least this much between two collections, at most 64 MB |

## `@NoAllocation`

A function with this annotation can not allocate on the managed heap, and neither can anything it calls. Release builds
check this after all optimizations and fail with the allocation, its position and the calls that lead to it. Debug builds do
not check it. The function is not inlined into its callers, and a function that the program never calls is not checked.

- **Objects** are fine when the compiler removes them, for example a `Point` that never leaves the function.
- **Objects from called functions** must disappear inside the function that creates them. Mark that function with
  `@ForceInline` when its result only disappears in the caller.
- **Arrays** always count as allocations.
- **Boxes** count unless the compiler removes them, also when the value is small enough for a cached box at run time.
- **Lambdas** are fine for inline functions and for functions with `@ForceInline`. A `var` that such a lambda captures is
  boxed, so use an object with a property instead.
- **Virtual calls** check every implementation that can be reached at that call.
- **Strings**: comparing, hashing and reading are fine. Joining, slicing and formatting allocate.
- **Failures**: code that always ends in an exception which leaves the function may allocate, such as the message of
  `require`. Code in a `catch` block may not.
- **Lazy initialization** counts when the first use of a property or object can run inside the function.
- **Suspending functions** count when they need an object for their state.
- **Foreign functions** are trusted.

## `FlatArray` and `FlatList`

They store their elements one after the other in memory instead of as references to objects. `Array<Vec3>` holds references,
`FlatArray<Vec3>` holds the numbers themselves.

```kotlin
value class Vec3(val x: Float, val y: Float, val z: Float)

val positions = FlatArray(1000) { Vec3(it.toFloat(), 0f, 0f) }
positions[3] = positions[3].copy(y = 1f)
```

- **Value classes with several properties** need the options `-XXLanguage:+FullValueClasses` and
  `-XXLanguage:+NameBasedDestructuring` with Kotlin 2.4. They are flat up to 16 values, also in variables, parameters and
  properties. Larger ones, and nullable ones, are objects.
- **Layout**: the properties in their order, each aligned to its size. References take 4 bytes.
- **Reading and writing** needs the exact element type, so functions with a type parameter must be `inline` and `reified`.
  An array that a cast gave the wrong element type throws a `ClassCastException`.
- **Several threads**: another thread can see an element, or a `var` with such a class, half written. Memory stays safe.
  Mark a `var` with `@Volatile` to always store it whole.
- **Other compilers** store boxed objects, so the same source runs there as well.

## Ownership and borrows

These annotations are optional. Sora checks code that uses them and refuses to build programs that break the rules, in debug
and in release builds. It also closes owned values where their variable ends, so `close()` is only needed to do it earlier. Other
compilers ignore the annotations: the same source runs there, but nothing is checked and only a written `close()` or `use { }`
closes a value.

```kotlin
@Owned
class Texture(val id: Int) : AutoCloseable {
    var uses = 0
        private set

    @Exclusive
    fun use() { uses++ }

    override fun close() = release(id)
}

fun draw(@Borrowed texture: Texture) = println(texture.id)

fun main() {
    val texture = Texture(1)
    draw(texture)
    texture.use()
    val other = texture
    draw(texture)
    println(other.uses)
}
```

Sora calls `other.close()` at the end of `main`.

The second `draw` is refused:

```
Main.kt:19:5: main uses `texture` after it was moved
    moved at Main.kt:18:17
    Use it before, or give the variable a new value.
```

One build lists all problems. The check covers every function in files that use these annotations or a class with them, also
functions that the program never calls.

| Annotation | On | Meaning |
| --- | --- | --- |
| `@Owned` | class | Has one owner, which closes it exactly once or passes it on. The class needs a `close()` |
| `@Owned` | function | The caller owns the result. This is the default when the result type is such a class |
| `@Borrowed` | parameter | The function only uses the value while it runs and does not keep or close it |
| `@Borrowed` | function, getter | The result belongs to one of the arguments and ends with it |
| `@Borrowed` | class | The class holds borrows, such as a cursor. It can not be stored or outlive what it borrows |
| `@Exclusive` | parameter, function | A borrow that may change the value. On a function it applies to `this` |
| `@Consumes` | parameter, function | The function becomes the owner. On a function it applies to `this` |
| `@Send` | class, type or lambda parameter | The value can move to another thread |
| `@Sync` | class, type or lambda parameter | Several threads can use the value at once |
| `@Trusted` | class, function | The body is not checked, and callers rely on its annotations |

### Rules

- **Moving**: assigning an owned value to another variable, returning it, storing it in a field of an owned class and passing
  it to a parameter move it. A parameter with an owned type takes ownership unless it says `@Borrowed` or `@Exclusive`.
- **Closing** is automatic. A variable or parameter that still owns its value closes it at the end of its block, also when the
  block ends with `return`, `break`, `continue` or an exception. The variable that was declared last closes first. A new value
  for a `var` closes the old one. A value without a variable that is passed on, as in `join(Texture(1), load())`, closes when a
  later argument throws or leaves the block. Calling `close()` or `use { }` earlier is allowed, but nothing can close a value
  twice. When only one branch moves a value, the code after it can not use it.
- **Close it yourself** when a value has no variable, as in `Texture(1).id`, when a lambda that is not inlined moves it, and in
  `tailrec` functions. The build fails when such a value stays open.
- **Owned fields**: only owned classes can have them, and their `close()` must close each one. To take a value out of a `var`,
  store a new one before other code runs.
- **Constructors** that throw close the owned fields they already set, the last one first, and then call `close()` of an owned
  superclass. The `close()` of the class itself does not run, because the object was never complete. A constructor that closes
  or moves such a field itself has to clean up that field on every path.
- **Methods** borrow `this`. They need `@Exclusive` to change it and `@Consumes` to close it. Setters count as `@Exclusive`.
- **Borrows** can be read and passed on as borrows. They can not be stored, returned from a function without `@Borrowed`,
  captured by a lambda that can run later, or used after a suspension point.
- **Exclusive borrows** can not overlap another use of the same value in one call.
- **Lambdas** of inline functions are checked as part of the function around them. For other functions, `@Borrowed` on the
  parameter promises that the lambda does not run after the call. Owned values that such a lambda receives are borrows, and
  `@Exclusive` lets it change them.

### `Arc`, `Weak` and `Mutex`

```kotlin
val shared = Arc(Texture(1))
val second = shared.clone()
draw(second.value)
```

`Arc<T>` shares one value. `clone()` counts one more owner and allocates nothing, `close()` counts one less, and the last one
closes the content. `value` is a borrow for reading. `unwrap()` closes the `Arc` and returns the content when no other owner
is left. `downgrade()` creates a `Weak<T>`, and its `upgrade()` returns `null` after the content was closed. A `Weak` keeps the
memory of the content until the collector frees both.

`Mutex<T>` holds a value that only one thread uses at a time. The value can not leave the lambda:

```kotlin
val names = Mutex(ArrayList<String>())
names.withLock { it.add("a") }
```

A thread that locks a `Mutex` twice waits forever, and waiting threads continue in no fixed order.

### Jobs

```kotlin
parallel {
    job { draw(first) }
    job { draw(second) }
}
parallelFor(0..<1000) { index -> update(index) }
val roots = FloatArray(1000).also { values -> values.parallelFill { sqrt(it.toFloat()) } }
```

All jobs have ended when these functions return, also when one fails. The first exception is then thrown again and holds the
others as suppressed exceptions. `parallel` runs different jobs, `parallelFor` runs one action for every index, and
`parallelFill` sets every element of an array. The threads start with the first job and are used again. The thread that waits
also runs jobs, so jobs can start further jobs. `parallelism` is the number of threads that can work at once.

A job can use what its surroundings own when the type is `Sync`, and take over values that are `Send`. Several jobs can not
change the same value: use a `Mutex`, an atomic value or a slice for each job.

- **Both** are numbers, strings, enums, atomic values with such content, and final classes whose properties are all `val` and
  have such types.
- **Owned classes** with `var` properties are both as well, because changing them needs an exclusive borrow.
- **Only `Send`** are arrays, the standard collections and `StringBuilder` when their content can not change, and final classes
  made of such parts. `parallelFor` and `parallelFill` wait for their jobs, so those may still read arrays, `List`, `Set` and
  `Map` from outside.
- **Neither** are interfaces, open classes and function values. When such a class is safe, mark it with `@Send` or `@Sync`. The
  mark is trusted.

### `NativeBuffer` and `Slice`

```kotlin
NativeBuffer(1000) { Vec3(0f, 0f, 0f) }.use { positions ->
    positions[3] = Vec3(1f, 2f, 3f)
    positions.parallelSlices { start, slice ->
        for (index in slice.indices) slice[index] = Vec3((start + index).toFloat(), 0f, 0f)
    }
}
```

`NativeBuffer<T>` stores elements like `FlatArray`, but outside the heap, so the collector neither scans nor counts it, and
`close()` frees the memory at once. The elements must be numbers, `Boolean`, `Char` or value classes of them. Types with
references are refused when the program is built. `slice(from, to)` is a view for reading, `exclusiveSlice(from, to)` one for
writing. Every access checks its index. Other compilers store boxed objects in an array.

`buffer[i] += x` does not compile with Kotlin 2.4, also for `FlatArray`. Write `buffer[i] = buffer[i] + x` or use `update`.

### `OwnedList`

```kotlin
OwnedList<Enemy>().use { enemies ->
    enemies.add(Enemy(100))
    enemies.updateEach { it.move() }
    enemies.removeAll { it.life == 0 }
    val strongest = enemies.removeAt(0)
    println(strongest.life)
}
```

`OwnedList<T>` is a list that grows and owns its elements. `add` moves a value into it. `close()`, `clear()`, `removeAll { }` and
`list[i] = x` close what they remove. `removeAt`, `swapRemove`, `removeLast` and `replace` give the element to the caller. `list[i]` and `forEach { }` lend elements for reading, `exclusive(i)` and `updateEach { }` for changing them. The build
fails when the source changes or closes the list while an element is lent. The list also works in programs without a collector.

### From Rust

| Rust | Here |
| --- | --- |
| `struct` that is not `Copy` | `@Owned class` |
| `Drop` | `close()`, which runs where the variable ends |
| `fn f(x: T)` | `fun f(x: T)` or `@Consumes x: T` |
| `fn f(x: &T)` | `fun f(@Borrowed x: T)` |
| `fn f(x: &mut T)` | `fun f(@Exclusive x: T)` |
| `&self`, `&mut self`, `self` | nothing, `@Exclusive`, `@Consumes` on the function |
| `fn f(x: &T) -> &U` | `@Borrowed fun f(@Borrowed x: T): U` |
| `struct Cursor<'a>` | `@Borrowed class Cursor` |
| `Option::take` | Read the field into a variable, then set it to `null` |
| `Arc<T>`, `Weak<T>` | `Arc<T>`, `Weak<T>` |
| `Mutex<T>` | `Mutex<T>` with `withLock { }` |
| `Send`, `Sync` | `@Send`, `@Sync` |
| `thread::scope`, `rayon` | `parallel { job { } }`, `parallelFor` |
| `Vec<T>` of values with `Drop` | `OwnedList<T>` |
| `Vec<T>` of plain values, `&[T]`, `&mut [T]` | `NativeBuffer<T>`, `slice()`, `exclusiveSlice()` |
| `unsafe` | `@Trusted` |

### What is not checked

- **Exceptions** close the variables they pass, but not a value without a variable, such as the first argument in
  `join(Texture(1), load())` when `load` throws. Values that a constructor already stored when it throws also stay open.
- **Ordinary classes**: a method or extension function of a class without annotations could keep a borrowed `this`. An
  ordinary object that was moved into an `Arc` or `Mutex` can still be reached through other references to it.
- **Files without annotations**: they can keep and close owned values that reach them as `Any` or through a type parameter.
  Passing one there from checked code is refused, but a cast back to the owned type is not followed.
- **`@Trusted`, `@Send` and `@Sync`** are believed.
- **Deadlocks** between several `Mutex`.
- **Wrong casts** of a `NativeBuffer` or `Slice` to other elements can read memory outside of the buffer.
- **Lifetimes** have no names. A function with several borrowed arguments and a borrowed result keeps all of them borrowed.

## Programs without a collector

With the binary option `gc=noop`, a release build leaves out the garbage collector:

```kotlin
kotlin.targets.withType<KotlinNativeTarget> { binaries.all { binaryOption("gc", "noop") } }
```

Nothing scans or moves memory, and no thread ever stops for it. The build fails with a list of all places that need a
collector:

```
2 places need a collector, but gc=noop leaves it out
Main.kt:15:40: creates game.Item
    in game.spawn (Main.kt:15:40)
    in game.main (Main.kt:42:5)
    Annotate the class with @Owned and close its objects, make it a value class, or create the object once in a top-level property.
```

Debug builds keep the collector and only check ownership in files that use these annotations. A release build checks ownership
in all files of the program.

| Memory | When it is freed |
| --- | --- |
| Objects of `@Owned` classes, `Arc`, `Mutex` | Right after their `close()` |
| `NativeBuffer`, `TextBuffer`, `OwnedList` | In `close()` |
| Lambdas for parameters with `@Borrowed`, and jobs | After the call or the job |
| Value classes, and objects that the compiler removes | They need no memory |
| Constants, and what top-level properties and `object`s create when they are set up | Never |
| Exceptions with their messages and stack traces | Never |

- **Not possible** at any other time: arrays, collections, joined strings, `Weak`, coroutines, lambdas that are kept, and numbers
  that are stored as `Any`. Create collections of a fixed size once in a top-level property. Use `OwnedList` for owned
  objects and `NativeBuffer` for plain values.
- **Exceptions** are for errors. A program that throws in every frame slowly uses more memory.
- **Constructors** that throw do not free the object that they were creating.
- **Two `Arc` that own each other** are never freed.
- **Text**: `println` prints constants. `TextBuffer` builds everything else, and one buffer can be used again for every frame:

```kotlin
TextBuffer().use { text ->
    text.append("Score: ")
    text.append(score)
    text.println()
}
```

- **Other compilers** know `gc=noop` too, but they never free ordinary objects and report nothing.

## `@ForceInline` and `@NeverInline`

They make the optimizer inline a function at every call or at none.
