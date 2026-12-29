package gg.sona.sora.service

fun main(arguments: Array<String>) {
    val (port, connections, warmup, requests) = arguments.map(String::toInt)
    val load = Load(port, connections)
    for (scenario in listOf("text", "orders", "receipts")) {
        load.run(scenario, warmup)
        println(load.run(scenario, requests))
    }
}
