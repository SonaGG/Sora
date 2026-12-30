package ownedlist

object Closed {
    var count = 0
    var sum = 0

    fun take(): String = "$count closed, sum $sum".also {
        count = 0
        sum = 0
    }
}
