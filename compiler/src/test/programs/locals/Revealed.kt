package locals

private class Revealed : Hidden<String>("revealed")

fun reveal() = Revealed().open()
