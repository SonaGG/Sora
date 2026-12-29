package gg.sona.sora.service

import kotlinx.serialization.json.Json
import java.util.concurrent.Executors
import java.util.zip.CRC32

class Load(private val port: Int, private val connections: Int) {
    fun run(scenario: String, requests: Int): String {
        val bodies = List(KINDS) { request(scenario, it.toLong() + 1) }
        val times = LongArray(requests)
        val sums = LongArray(connections)
        val start = System.nanoTime()
        Executors.newFixedThreadPool(connections).use { pool ->
            List(connections) { index -> pool.submit { sums[index] = drive(bodies, times, index) } }.forEach { it.get() }
        }
        val seconds = (System.nanoTime() - start) / 1e9
        times.sort()
        val shares = listOf(0.5, 0.95, 0.99, 0.999).joinToString(" ") { "${times[((times.size - 1) * it).toInt()] / 1000}" }
        return "$scenario ${(requests / seconds).toInt()} $shares ${sums.sum()}"
    }

    private fun drive(bodies: List<ByteArray>, times: LongArray, index: Int): Long {
        val hash = CRC32()
        var sum = 0L
        Connection(port).use { connection ->
            for (request in index until times.size step connections) {
                val start = System.nanoTime()
                val body = connection.exchange(bodies[request % KINDS])
                times[request] = System.nanoTime() - start
                hash.reset()
                hash.update(body)
                sum += hash.value
            }
        }
        return sum
    }

    private fun request(scenario: String, id: Long): ByteArray {
        val body = if (scenario == "receipts") Json.encodeToString(Catalog.order(id)) else ""
        val target = if (scenario == "orders") "GET /orders/$id" else if (scenario == "receipts") "POST /receipts" else "GET /text"
        val content = if (body.isEmpty()) "" else "Content-Type: application/json\r\nContent-Length: ${body.length}\r\n"
        return "$target HTTP/1.1\r\nHost: localhost\r\nAccept: */*\r\n$content\r\n$body".toByteArray()
    }

    private companion object {
        const val KINDS = 256
    }
}
