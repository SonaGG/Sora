package gg.sona.sora.service

import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.Socket

class Connection(port: Int) : AutoCloseable {
    private val socket = Socket(InetAddress.getLoopbackAddress(), port).apply { tcpNoDelay = true }
    private val input = BufferedInputStream(socket.getInputStream(), 1 shl 16)
    private val output = socket.getOutputStream()

    fun exchange(request: ByteArray): ByteArray {
        output.write(request)
        output.flush()
        val status = line()
        check(status.startsWith("HTTP/1.1 200")) { status }
        var length = -1
        while (true) {
            val header = line()
            if (header.isEmpty()) break
            if (header.startsWith("content-length:", ignoreCase = true)) length = header.substringAfter(':').trim().toInt()
        }
        return if (length >= 0) input.readNBytes(length) else chunks()
    }

    override fun close() = socket.close()

    private fun chunks(): ByteArray {
        var body = ByteArray(0)
        while (true) {
            val size = line().toInt(16)
            body += input.readNBytes(size)
            line()
            if (size == 0) return body
        }
    }

    private fun line(): String {
        val text = StringBuilder()
        while (true) {
            val byte = input.read()
            check(byte >= 0) { "The server closed the connection" }
            if (byte == '\n'.code) return text.toString()
            if (byte != '\r'.code) text.append(byte.toChar())
        }
    }
}
