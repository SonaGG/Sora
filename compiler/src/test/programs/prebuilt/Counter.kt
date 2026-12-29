package prebuilt

class Counter(var count: Int, val label: String?) {
    val doubled get() = count * 2
}
