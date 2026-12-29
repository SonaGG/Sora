package delegates

class Computed(private val compute: () -> Int) {
    operator fun getValue(owner: Any?, property: Any?): Int = compute()
}
