import pathlib
import sys

TEMPLATE = """package app.part{i}

import app.shared.Shape
import app.shared.Visitor
import app.shared.fold

data class Item{i}(val id: Int, val name: String, val weight: Double)

class Square{i}(private val side: Double) : Shape {{
    override val area: Double get() = side * side
    override fun describe(): String = "square {i} of $side"
}}

class Circle{i}(private val radius: Double) : Shape {{
    override val area: Double get() = 3.14159 * radius * radius
    override fun describe(): String = "circle {i} of $radius"
}}

class Counter{i} : Visitor<Item{i}> {{
    private val counts = HashMap<String, Int>()
    var total = 0
        private set

    override fun visit(value: Item{i}) {{
        val current = counts[value.name] ?: 0
        counts[value.name] = current + value.id
        total += value.id
    }}

    fun top(limit: Int): List<String> =
        counts.entries.sortedByDescending {{ it.value }}.take(limit).map {{ "${{it.key}}=${{it.value}}" }}
}}

enum class Mode{i}(val factor: Int) {{
    SLOW(1),
    NORMAL({f}),
    FAST(9),
    ;

    fun apply(value: Int): Int = when (this) {{
        SLOW -> value - factor
        NORMAL -> value * factor
        FAST -> value shl 1
    }}
}}

{helpers}
fun run{i}(seed: Int): Int {{
    val items = List(8) {{ Item{i}(it + seed, "item${{it % 3}}", it * 1.5) }}
    val counter = Counter{i}()
    items.forEach(counter::visit)
    val shapes = listOf<Shape>(Square{i}(seed.toDouble()), Circle{i}(seed + 0.5))
    var result = counter.total + counter.top(2).size
    for (shape in shapes) result += shape.area.toInt() + shape.describe().length
    for (mode in Mode{i}.entries) result += mode.apply(seed)
{calls}
    return result{next}
}}
"""

HELPER = """fun helper{i}_{h}(input: Int, text: String): Int {{
    val values = IntArray(16) {{ (it * {k} + input) % 31 }}
    var sum = 0
    for (index in values.indices) {{
        if (values[index] % 2 == 0) sum += values[index] else sum -= index
    }}
    val label = when {{
        sum > 40 -> "large $sum"
        sum < 0 -> "negative $text"
        else -> text + sum
    }}
    val lengths = label.split(' ').filter {{ it.isNotEmpty() }}.map {{ it.length + {h} }}
    return try {{
        lengths.fold(sum) {{ left, right -> left * 3 + right }}
    }} catch (failure: IllegalStateException) {{
        failure.message?.length ?: {k}
    }}
}}
"""

SHARED = """package app.shared

interface Shape {
    val area: Double
    fun describe(): String
}

interface Visitor<T> {
    fun visit(value: T)
}

inline fun <T, R> List<T>.fold(start: R, combine: (R, T) -> R): R {
    var current = start
    for (element in this) current = combine(current, element)
    return current
}
"""


def main():
    output = pathlib.Path(sys.argv[1])
    count = int(sys.argv[2])
    edited = len(sys.argv) > 3
    helpers = 3
    output.mkdir(parents=True, exist_ok=True)
    (output / "Shared.kt").write_text(SHARED)
    for i in range(count):
        factor = 7 if edited and i == count // 2 else 3
        text = TEMPLATE.format(
            i=i,
            f=3,
            helpers="\n".join(HELPER.format(i=i, h=h, k=h + factor) for h in range(helpers)),
            calls="\n".join(f'    result += helper{i}_{h}(result, "text{h}")' for h in range(helpers)),
            next=f" + app.part{i - 1}.run{i - 1}(seed)" if i % 10 else "",
        )
        (output / f"Part{i}.kt").write_text(text)
    calls = "\n".join(f"    total += app.part{i}.run{i}({i})" for i in range(count) if i % 10 == 9 or i == count - 1)
    (output / "Main.kt").write_text(f"package app\n\nfun main() {{\n    var total = 0\n{calls}\n    println(total)\n}}\n")


main()
