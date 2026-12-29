package gg.sona.sora.service

object Catalog {
    fun order(id: Long): Order {
        val items = List((4 + id % 9).toInt()) { item(id * 31 + it) }
        val note = if (id % 3 == 0L) "Leave \"$id\" at the door\nand ring twice" else null
        return Order(id, "customer-${id % 997}", note, items, mapOf("region" to "r${id % 7}", "channel" to "web", "priority" to "${id % 5}"))
    }

    private fun item(seed: Long): Item {
        val tags = List((seed % 4).toInt()) { "tag${(seed + it) % 20}" }
        return Item("SKU-${seed % 10_000}", "Product number ${seed % 10_000}", (1 + seed % 5).toInt(), 199 + seed * 7 % 9_000, tags)
    }
}
