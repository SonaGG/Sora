package companions

fun main() {
    println("tag")
    println(Section().tag.name)
    println("size")
    println(Size(4).twice())
    println("checked")
    Checked(1)
    println("length")
    println(Length("abc").value)
    println("amount")
    val amount: Any = listOf(Amount(2)).first()
    println((amount as Amount).value)
    println("reused")
    println(Size(5).value + Length(6).value)
}
