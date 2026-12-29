package special

class Rule(first: (Item) -> Int, second: (Item) -> Int, usesFirst: Boolean) {
    val key: (Item) -> Int = if (usesFirst) first else second
    var changing: (Item) -> Int = first
}
