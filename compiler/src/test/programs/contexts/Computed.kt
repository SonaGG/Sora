package contexts

class Computed(val compute: () -> Int) {
    operator fun getValue(owner: Any?, property: Any?): Int = compute()
}
