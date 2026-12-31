package closing

import gg.sona.sora.*

fun main() {
    ends()
    println(returnsEarly(true))
    println(returnsEarly(false))
    loops()
    moves(true)
    moves(false)
    replaces()
    fills(true)
    fills(false)
    nulls(null)
    nulls("present")
    failures()
    takes(Part("argument"))
    uses()
    nests()
    kinds()
    borrows()
    println(value())
    elvis(null)
    elvis(Part("elvis"))
    paths()
    lambdas()
    arguments()
    constructors()
    shelves()
}
