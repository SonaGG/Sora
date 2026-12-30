package rejected.tricky

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import gg.sona.sora.parallel
import rejected.Handle

fun upcasts() {
    val any: Any = Handle("a")
    println(any.hashCode())
}

fun closesInLambdaTwice() {
    val handle = Handle("a")
    val close = { handle.close() }
    close()
    close()
}

fun usesInFinallyAfterReturn(): Handle {
    val handle = Handle("a")
    try {
        return handle
    } finally {
        println(handle.name)
    }
}

fun usesOnSecondIteration(count: Int) {
    var borrowed: Handle? = null
    for (index in 0..<count) {
        val handle = Handle("a")
        println(borrowed?.name)
        borrowed = nameOf(handle)
        handle.close()
    }
}

@Borrowed
fun nameOf(@Borrowed handle: Handle): Handle = handle

fun returnsLambdaResult(): Any = run { Handle("a") }

fun borrowEscapesThroughVariable(@Borrowed handle: Handle): Any {
    val result: Any = nameOf(handle)
    return result
}

fun assignsToOuter() {
    var kept: Handle? = null
    Handle("a").use { kept = it }
    println(kept?.name)
}

fun ambiguousBorrow(flag: Boolean, @Borrowed borrowed: Handle) {
    val chosen = if (flag) borrowed else Handle("b")
    println(chosen.name)
}

fun argumentAfterMove() {
    val handle = Handle("a")
    twoHandles(handle, handle)
}

fun twoHandles(first: Handle, second: Handle) {
    first.close()
    second.close()
}

fun changedWhileArgument(@Exclusive handle: Handle) = readsAfter(nameOf(handle), handle.write())

fun readsAfter(@Borrowed handle: Handle, unit: Unit) = println(handle.name + unit)

fun <T> identity(value: T): T = value

fun throughGeneric() {
    val handle = Handle("a")
    identity(handle).close()
}

fun inPair() {
    val pair = Handle("a") to 1
    println(pair.second)
}

fun inVararg() {
    val handles = arrayOf(Handle("a"), Handle("b"))
    println(handles.size)
}

fun inTemplate(): String = "${Handle("a")}"

fun lazily() {
    val handle by lazy { Handle("a") }
    println(handle.name)
}

fun nestedJob() {
    val handle = Handle("a")
    parallel {
        job {
            parallel { job { handle.close() } }
            println(handle.name)
        }
    }
}

fun closesInCatch() {
    val handle = Handle("a")
    try {
        handle.close()
    } catch (_: IllegalStateException) {
        handle.close()
    }
}

fun computed(): Int = computedHandle.name.length

val computedHandle: Handle get() = Handle("a")
