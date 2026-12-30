@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class, kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

package flat

import kotlin.concurrent.atomics.AtomicReference
import kotlin.native.identityHashCode
import kotlin.native.ref.WeakReference

fun main() {
    movers()
    bodies()
    shapes()
    words()
    optional()
    failures()
    captured()
    identity()
    references()
    construction()
    others()
}

fun movers() {
    val movers = List(4) { if (it % 2 == 0) Mover(Place(it.toFloat(), -0f), "mover $it") else Runner(Place(it * 30f, Float.NaN), "runner $it", Label("label $it", it)) }
    repeat(5) { turn -> for (mover in movers) mover.step(Place(turn * 4f, 1f)) }
    for (mover in movers) {
        println(mover)
        if (mover is Runner) println("${mover.home} ${mover.label.text} ${mover.label.number} ${mover.steps}")
    }
    println(movers[1].place == movers[1].place)
    println(movers[0].place == movers[2].place)
    println(movers[0].place.hashCode() == Place(40f, 5f).hashCode())
    println(movers.map { it.place }.maxBy { it.x })
}

fun bodies() {
    val bodies = List(3) { Body(Speed(it.toFloat(), -0f), Speed(0.5f, it * 2f)) }
    repeat(4) { for (body in bodies) body.push(body.start) }
    for (body in bodies) println("${body.speed.x} ${body.speed.y} ${body.start.x}")
}

fun shapes() {
    val shape = Shape("shape", Segment(Place(1f, 2f), Place(3f, 6f)), Label("edge", 9))
    println("${shape.name} ${shape.edge.middle()} ${shape.edge.from} ${shape.label.text}${shape.label.number}")
    println(farthest(listOf(shape, Shape("other", Segment(Place(9f, 0f), Place(9f, 2f)), Label("far", 1)))))
}

fun farthest(shapes: List<Shape>): Place {
    var best = Place(0f, 0f)
    for (shape in shapes) {
        val middle = shape.edge.middle()
        if (middle.x > best.x) best = middle
    }
    return best
}

fun words() {
    val machine = Machine(Flags(true, '\uFFFF', -1, -2), Tag("first"))
    println("${machine.flags.isOn} ${machine.flags.letter.code} ${machine.flags.small} ${machine.flags.short}")
    machine.flags = Flags(false, 'a', Byte.MIN_VALUE, Short.MAX_VALUE)
    println("${machine.flags.isOn} ${machine.flags.letter} ${machine.flags.small} ${machine.flags.short}")
    repeat(3) { machine.tag = Tag(machine.tag.text + it) }
    println(machine.tag.text)
    val mirror = Mirror(Twin(-1, Int.MIN_VALUE))
    println("${mirror.twin.left} ${mirror.twin.right}")
    mirror.twin = Twin(mirror.twin.right, mirror.twin.left)
    println("${mirror.twin.left} ${mirror.twin.right}")
    World.origin = Twin(World.origin.right, World.origin.left)
    println("${World.origin.left} ${World.origin.right}")
}

fun optional() {
    val known = mapOf("a" to Mirror(Twin(1, 2)), "b" to Mirror(Twin(3, 4)))
    for (name in listOf("a", "b", "c")) println(sum(known, name))
}

fun sum(known: Map<String, Mirror>, name: String): Int {
    val twin = known[name]?.twin ?: return -1
    return twin.left + twin.right
}

fun failures() {
    val mirror = Mirror(Twin(5, 6))
    for (limit in listOf(1, 10)) {
        try {
            mirror.twin = swapped(mirror.twin, limit)
            println("swapped ${mirror.twin.left}")
        } catch (exception: IllegalStateException) {
            println("${exception.message} ${mirror.twin.left}")
        } finally {
            println("after ${mirror.twin.right}")
        }
    }
}

fun swapped(twin: Twin, limit: Int): Twin {
    if (twin.left > limit) throw IllegalStateException("over $limit")
    return Twin(twin.right, twin.left)
}

fun captured() {
    var place = Place(1f, 1f)
    val moves = List(3) { index -> { place += Place(index.toFloat(), 0f) } }
    moves.forEach { it() }
    println(place)
}

fun identity() {
    val compared = Compared(1, 2)
    val holder = ComparedHolder(compared)
    println(holder.compared === compared)
    holder.compared = Compared(1, 2)
    println(holder.compared === compared)
    println(holder.compared === holder.compared)
    val hashed = Hashed(1, 2)
    println(HashedHolder(hashed).hashed.identityHashCode() == hashed.identityHashCode())
    val named = Named(1, 2)
    println(NamedHolder(named).named.toString() == named.toString())
    val strict = Strict(1, 2)
    println(StrictHolder(strict).strict == strict)
    println(StrictHolder(strict).strict == Strict(1, 2))
}

fun references() {
    val weak = Weak(1, 2)
    val holder = WeakHolder(weak)
    println(WeakReference(holder.weak).get() === weak)
    val exchanged = Exchanged(1, 2)
    val cell = AtomicReference(exchanged)
    println(cell.compareAndSet(exchanged, Exchanged(3, 4)))
    println(cell.compareAndSet(exchanged, Exchanged(5, 6)))
    println(cell.load().a)
    val shared = SharedHolder(Shared(7, 8))
    shared.shared = Shared(shared.shared.b, shared.shared.a)
    println("${shared.shared.a} ${shared.shared.b}")
}

fun construction() {
    val registry = ArrayList<Leaky>()
    val leaky = LeakyHolder(Leaky(registry, 4))
    println(leaky.leaky.b)
    val optional = OptionalHolder(null)
    println(optional.optional?.a)
    println(runCatching { optional.late }.isFailure)
    optional.optional = Optional(1, 2)
    optional.late = Optional(3, 4)
    println("${optional.optional?.b} ${optional.late.a}")
}

fun others() {
    val chain = ChainHolder(Chain(1, Chain(2, Chain(3, null))))
    chain.chain = Chain(0, chain.chain)
    println(generateSequence(chain.chain) { it.next }.map { it.value }.toList())
    val sized = SizedHolder(Small(1, 2))
    println(sized.sized.size)
    sized.sized = Large(5, 6)
    println(sized.sized.size)
    val counter = CounterHolder(Counter(0, 2))
    val same = counter.counter
    repeat(3) { counter.counter.count += same.step }
    println("${same.count} ${counter.counter.count}")
    val wide = WideHolder(Wide(Long.MIN_VALUE, 1))
    wide.wide = Wide(wide.wide.b, wide.wide.a)
    println("${wide.wide.a} ${wide.wide.b}")
}
