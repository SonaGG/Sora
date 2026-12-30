package references

import kotlin.reflect.KCallable
import kotlin.reflect.KFunction

var level = 3

fun twice(value: Int): Int = value * 2

fun twice(value: String): String = value + value

fun greet(name: String = "world", vararg marks: Char): String = "hello $name" + marks.concatToString()

fun <T> T.shown(): String = "<$this>"

suspend fun later(value: Int): Int = value

fun describe(callable: KCallable<*>) = println("${callable.name}: $callable, ${callable.returnType}")

fun compare(label: String, left: Any, right: Any) {
    val hashes = if (left == right) left.hashCode() == right.hashCode() else true
    println("$label: ${left == right} ${right == left} $hashes")
}

fun call(action: () -> Unit): Any = action

fun one(action: (Int) -> Int): Any = action

fun suspending(action: suspend (Int) -> Int): Any = action

fun names() {
    fun local(value: Int): Int = value
    val number: (Int) -> Int = ::twice
    println((number as KFunction<*>).name)
    describe(::greet)
    describe(::later)
    describe(::local)
    describe(::Counter)
    describe(Counter::add)
    describe(Counter::total)
    describe(Counter(1)::start)
    describe(::level)
    describe(Int::shown)
}

fun equality() {
    val number: (Int) -> Int = ::twice
    val text: (String) -> String = ::twice
    compare("same function", ::level, ::level)
    compare("same overload", number, one(::twice))
    compare("other overload", number, text)
    compare("bound equal", Counter(1)::add, Counter(1)::add)
    compare("bound different", Counter(1)::add, Counter(2)::add)
    compare("bound and unbound", Counter(1)::add, Counter::add)
    compare("bound numbers", 1::shown, 1::shown)
    compare("bound strings", "a"::shown, "b"::shown)
    compare("constructor", ::Counter, ::Counter)
    compare("coerced to unit", call(::greet), call(::greet))
    compare("coerced and plain", call(::greet), ::greet)
    compare("suspend conversion", suspending(::twice), one(::twice))
    compare("suspend", ::later, ::later)
    compare("property bound", Counter(1)::total, Counter(1)::total)
    compare("property and function", Counter::total, Counter::add)
    compare("lambdas", { 1 }, { 1 })
}

fun captured() {
    var count = 0
    fun increase(): Int = ++count
    val first: () -> Int = ::increase
    val second: () -> Int = ::increase
    println("${first()} ${second()} ${first == second} $count")
}

fun wrapped() {
    val action: () -> String = { "ran" }
    val other: () -> String = { "ran" }
    compare("wrapped same", Task(action), Task(action))
    compare("wrapped other", Task(action), Task(other))
    compare("wrapped reference", Task(1::shown), Task(1::shown))
    compare("wrapper constructor", ::Task, ::Task)
    println(Task(action).hashCode() == action.hashCode())
    println(Task(1::shown).run())
}

fun sets() {
    val references = setOf<Any>(Counter::total, Counter::start, Counter::total, ::Counter, ::Counter, ::level)
    println(references.size)
    println(::level.apply { set(get() + 1) }.get())
}

fun String?.orMissing(): String = this ?: "missing"

fun Any?.described(): String = "any $this"

fun constants() {
    val references = listOf((null as String?)::orMissing, ("x" as String?)::orMissing, (null as String?)::orMissing, ("x" as String?)::orMissing)
    println(references.map { first -> references.map { it == first } })
    val missing = (null as String?)::orMissing
    val present = ("x" as String?)::orMissing
    val again = (null as String?)::orMissing
    println("${missing == present} ${present == missing} ${missing == again} ${missing()} ${present()}")
    val number = (5 as Any?)::described
    val nothing = (null as Any?)::described
    println("${number == nothing} ${nothing == number} ${number()} ${nothing()}")
}

fun main() {
    names()
    equality()
    captured()
    wrapped()
    sets()
    constants()
}
