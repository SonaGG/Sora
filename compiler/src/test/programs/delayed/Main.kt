package delayed

private var kept: Point? = null
private val all = ArrayList<Point>()

private fun rare(count: Int): Int {
    var sum = 0
    for (index in 1..count) {
        val point = Point(index, index xor 5, all)
        sum += point.x * point.y
        if (index % 4_096 == 4_095) {
            kept = point
            sum += kept!!.x
        }
        if (point.tag == null) sum--
    }
    return sum
}

private fun changed(holder: Holder, count: Int): Int {
    var sum = 0
    for (index in 1..count) {
        val point = Point(index, 1, holder)
        point.y += index
        if (index % 300 == 7) {
            holder.other = point
            point.y *= 2
        }
        point.y++
        sum += point.y
    }
    return sum
}

private fun branches(holder: Holder, count: Int): Int {
    var sum = 0
    for (index in 1..count) {
        if (index % 3 == 0) holder.point = Point(index, 2, "third$index") else holder.point = Point(index, 3, "other$index")
        sum += holder.point!!.y
    }
    return sum
}

private fun both(first: Holder, second: Holder, count: Int): Boolean {
    var isSame = true
    for (index in 1..count) {
        val point = Point(index, 4, null)
        if (index % 97 == 0) {
            first.point = point
            second.other = point
            isSame = isSame && first.point === second.other && first.point === point
        } else if (index % 89 == 0) {
            all.add(point)
        }
    }
    return isSame
}

private fun failing(count: Int): String {
    for (index in 1..count) {
        val point = Point(index, 0, "at")
        if (index == 1_500) throw IllegalStateException("${point.tag} ${point.x} ${point.y}")
    }
    return "none"
}

private fun churn(): Int = List(2_000) { "text$it" }.sumOf { it.length }

private fun describe(point: Point?) = "${point?.x} ${point?.y}"

fun main() {
    val first = Holder()
    val second = Holder()
    println("${churn()} ${List(5) { rare(50_000) }.sum()} ${changed(first, 4_000)} ${both(second, first, 1_000)}")
    println("${describe(kept)} ${churn()} ${describe(kept)} ${kept?.tag === all} ${describe(second.point)} ${second.point === first.other}")
    println("${changed(second, 1_000)} ${branches(first, 1_000)} ${churn()}")
    println("${describe(first.point)} ${first.point?.tag} ${describe(second.other as Point)} ${(second.other as Point).tag === second}")
    println("${all.size} ${all.sumOf { it.x }} ${runCatching { failing(2_000) }.exceptionOrNull()?.message}")
}
