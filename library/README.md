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

## `@ForceInline` and `@NeverInline`

They make the optimizer inline a function at every call or at none.
