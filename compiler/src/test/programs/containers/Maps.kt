package containers

fun mapping() {
    val map = mutableMapOf<String, Item>("a" to Apple())
    map["b"] = Berry("mapped")
    println("${map.getValue("b").name} ${map["a"]?.name} ${map["c"] == null}")
    map.entries.first().setValue(Berry("entry"))
    println(map.values.joinToString { it.name })
    val hashed = HashMap<Item, Item>()
    val key = Berry("key")
    hashed[Apple()] = Apple(2)
    hashed[key] = key
    println(hashed.keys.map { it.name }.sorted())
    println(hashed[key]?.name)
    for (index in 0..<40) map["$index"] = Apple(index)
    println(map["39"]?.name + map["a"]?.name)
    println(map.getOrPut("late") { Berry("late") }.name)
}

fun collecting() {
    val set = linkedSetOf<Item>(Apple())
    set += Berry("unique")
    println(set.map { it.name })
    val groups = listOf(Apple(), Berry("grouped"), Apple(3)).groupBy { it is Berry }
    println(groups.getValue(true).first().name + groups.getValue(false).last().name)
    println(listOf<Item>(Apple(), Berry("sequence")).asSequence().filter { it.name.length > 6 }.map { it.name }.toList())
    println(listOf(listOf<Item>(Apple()), listOf<Item>(Berry("flat"))).flatten()[1].name)
    println(listOf<Item>(Apple()).zip(listOf<Item>(Berry("zipped"))).first().second.name)
}
