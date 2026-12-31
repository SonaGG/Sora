package closing

fun shelves() {
    for (count in listOf(0, 3)) attempt {
        val shelf = Shelf("shelf", count)
        shelf.fill("second")
        shelf.keep(null)
        shelf.keep(Part("spare"))
        shelf.keep(Part("newer"))
        shelf.renumber(7)
        shelf.repeats()
        shelf.wraps()
        shelf.chooses(false)
        shelf.chooses(true)
        shelf.keep(null)
        shelf.fails("broken")
    }
}
