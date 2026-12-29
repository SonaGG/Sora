package gg.sona.sora.service

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

object Pricing {
    suspend fun receipt(order: Order): Receipt = coroutineScope {
        val totals = order.items.map { item -> async { item.quantity * item.cents } }.awaitAll()
        val lines = order.items.mapIndexed { index, item -> "${item.quantity} x ${item.title} = ${totals[index]}" }
        val cents = totals.sum()
        Receipt(order.id, lines, order.items.sumOf(Item::quantity), cents, if (cents > 50_000) 0.05 else 0.0)
    }
}
