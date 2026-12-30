package setup

class Failing : Broken() {
    companion {
        val value = note("never")
    }
}
