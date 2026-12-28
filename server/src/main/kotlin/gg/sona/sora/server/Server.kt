package gg.sona.sora.server

import gg.sona.sora.client.CompilerServer
import gg.sona.sora.client.Protocol
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.HexFormat
import java.util.Properties
import java.util.concurrent.atomic.AtomicInteger

class Server(private val state: Path, private val command: CompileCommand) {
    private val token = HexFormat.of().formatHex(ByteArray(TOKEN_SIZE).also(SecureRandom()::nextBytes))
    private val active = AtomicInteger()

    fun run() {
        ServerSocket(0, BACKLOG, InetAddress.getLoopbackAddress()).use { socket ->
            socket.soTimeout = IDLE_TIMEOUT
            publish(socket.localPort)
            while (true) {
                val connection = try {
                    socket.accept()
                } catch (_: SocketTimeoutException) {
                    if (active.get() == 0) break else continue
                }
                active.incrementAndGet()
                Thread.ofPlatform().name("compile").stackSize(STACK_SIZE).start { serve(connection) }
            }
        }
    }

    private fun publish(port: Int) {
        val file = state.resolve(Protocol.STATE_FILE)
        val temporary = state.resolve("${Protocol.STATE_FILE}.tmp")
        val properties = Properties()
        properties[Protocol.PORT] = port.toString()
        properties[Protocol.TOKEN] = token
        Files.newOutputStream(temporary).use { properties.store(it, null) }
        Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    private fun serve(connection: Socket) {
        try {
            connection.use(::answer)
        } catch (failure: IOException) {
            System.err.println("Connection lost: ${failure.message}")
        } finally {
            active.decrementAndGet()
        }
    }

    private fun answer(connection: Socket) {
        connection.soTimeout = HANDSHAKE_TIMEOUT
        val input = DataInputStream(connection.getInputStream().buffered())
        if (input.readInt() != token.length) return
        val offered = ByteArray(token.length).also(input::readFully)
        if (!MessageDigest.isEqual(offered, token.toByteArray())) return
        connection.getOutputStream().write(CompilerServer.ACCEPTED)
        connection.soTimeout = 0
        val texts = List(input.readInt()) { CompilerServer.read(input) }
        println(texts.joinToString("\n  "))
        val output = DataOutputStream(connection.getOutputStream().buffered())
        val code = command.run(Path.of(texts.first()), texts.drop(1)) { message ->
            output.writeByte(Protocol.MESSAGE)
            CompilerServer.write(output, message)
        }
        output.writeByte(Protocol.EXIT)
        output.writeInt(code)
        output.flush()
    }

    private companion object {
        const val TOKEN_SIZE = 32
        const val BACKLOG = 50
        const val IDLE_TIMEOUT = 60 * 60 * 1000
        const val HANDSHAKE_TIMEOUT = 10_000
        const val STACK_SIZE = 64L * 1024 * 1024
    }
}
