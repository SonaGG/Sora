# sora-library

Kotlin API for programs that Sora compiles. The library is plain Kotlin Multiplatform code, so the stock Kotlin/Native
compiler and the JVM accept it as well. There the annotations have no effect and the counters stay at zero.

```kotlin
kotlin.sourceSets.commonMain.dependencies {
    implementation("gg.sona:sora-library:<version of the plugin>")
}
```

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

## `@ForceInline` and `@NeverInline`

They make the optimizer inline a function at every call or at none.
