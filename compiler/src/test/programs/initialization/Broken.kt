package initialization

val broken: String = fail("file")

val unbroken: String = compute()

fun compute(): String = "computed"
