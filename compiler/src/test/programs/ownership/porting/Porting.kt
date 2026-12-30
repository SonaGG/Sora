package ownership.porting

import gg.sona.sora.Borrowed
import gg.sona.sora.Slice
import gg.sona.sora.get
import gg.sona.sora.indices
import gg.sona.sora.parallel

private fun execute(initial: Resource, commands: List<Command>): Resource {
    var current = initial
    for (command in commands) {
        when (command) {
            is Rename -> {
                val next = Resource(command.to)
                current.close()
                current = next
            }
            is Hit -> repeat(command.times) { current.hit() }
            Quit -> return current
        }
    }
    return current
}

private fun choose(kind: Int): Resource = when (kind) {
    0 -> Resource("zero")
    1 -> Resource("one").also { it.hit() }
    else -> {
        val many = Resource("many")
        repeat(kind) { many.hit() }
        many
    }
}

private fun firstOf(first: String?, second: String?) {
    val found = Resource.load(first) ?: Resource.load(second) ?: Resource("fallback")
    found.close()
}

private fun hits(text: String): Int {
    val resource = try {
        Resource.parse(text)
    } catch (failure: IllegalArgumentException) {
        println(failure.message)
        return -1
    }
    resource.use { return it.hit() }
}

private fun nameOf(text: String): String {
    val resource = try {
        Resource.parse(text)
    } catch (_: IllegalArgumentException) {
        null
    }
    return resource?.use { it.name } ?: "none"
}

private fun prepared(): Resource {
    val resource = Resource("prepared")
    try {
        if (resource.hit() > 5) throw IllegalStateException("Too many")
    } catch (failure: Exception) {
        resource.close()
        throw failure
    }
    return resource
}

private fun loaded(names: List<String>): Int {
    var total = 0
    for (name in names) {
        val resource = Resource.load(name) ?: continue
        if (resource.name == "stop") {
            resource.close()
            break
        }
        total += resource.hit()
        resource.close()
    }
    return total
}

private fun early(flag: Boolean): Int {
    Resource("outer").use { outer ->
        if (flag) return outer.name.length
        Resource("inner").use { inner -> println(outer.name + inner.name) }
    }
    return 0
}

private fun last(count: Int) {
    var last: Resource? = null
    for (index in 0..<count) {
        last?.close()
        last = Resource("last$index")
    }
    last?.close()
}

private fun merge(first: Resource, second: Resource): Resource = Resource(first.intoName() + second.intoName())

private fun sum(@Borrowed values: Slice<Int>): Int =
    if (values.size > 2) sum(values.slice(0, values.size / 2)) + sum(values.slice(values.size / 2)) else sumAll(values)

private fun sumAll(@Borrowed values: Slice<Int>): Int {
    var total = 0
    for (index in values.indices) total += values[index]
    return total
}

private fun documents() {
    Document("document", 8).use { document ->
        document.cached().hit()
        document.note("first")
        println("${document.sum()} ${sum(document.cells())}")
        document.double()
        println(sum(document.cells()))
        document.shift()
        println(sum(document.cells()))
        document.dropCache()
        document.cached()
        document.takeCache()?.close()
    }
    val moved = Document("moved", 1)
    parallel { job { moved.use { it.note("in a job") } } }
}

fun main() {
    execute(Resource("start"), listOf(Hit(2), Rename("next"), Hit(1), Quit, Hit(9))).close()
    for (kind in 0..2) choose(kind).close()
    firstOf(null, "second")
    firstOf("", null)
    println("${hits(" ")} ${hits("text")} ${nameOf("")} ${nameOf("named")}")
    prepared().close()
    println(loaded(listOf("a", "", "b", "stop", "c")))
    println("${early(true)} ${early(false)}")
    last(3)
    println(merge(Resource("left"), Resource("right")).intoName())
    PipelineBuilder().first("x").second("y").build().use { println(it.describe()) }
    Holder(Resource("held")).use {
        it.cycle(2)
        it.replace(Resource("replaced"))
        it.swap(Resource("swapped")).close()
        println(it.name)
    }
    documents()
}
