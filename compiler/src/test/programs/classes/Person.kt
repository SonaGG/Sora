package classes

data class Person(val name: String, val age: Int, val boss: Person? = null)
