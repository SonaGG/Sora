package initialization

class BrokenCompanion {
    companion object {
        val value: String = fail("companion")
    }
}
