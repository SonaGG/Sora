package recursion

object Walker {
    tailrec fun walk(steps: Int): String = if (steps == 0) "arrived" else Walker.walk(steps - 1)
}
