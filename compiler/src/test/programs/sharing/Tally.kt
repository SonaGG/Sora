package sharing

import gg.sona.sora.Send

@Send
class Tally {
    var total = 0
    val seen = ArrayList<Int>()

    fun add(value: Int) {
        total += value
        seen.add(value)
    }
}
