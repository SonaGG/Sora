package transitions

class Link(val value: Int, val next: Link?) {
    fun sum(): Int {
        var total = 0
        var link: Link? = this
        while (link != null) {
            total += link.value
            link = link.next
        }
        return total
    }
}
