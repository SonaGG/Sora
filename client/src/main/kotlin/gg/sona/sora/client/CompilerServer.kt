package gg.sona.sora.client

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Properties

class CompilerServer(private val installation: Installation) {
    private val directory = stateDirectory()

    fun compile(arguments: List<String>): Int {
        val socket = connect() ?: ServerLauncher(installation, directory).launch(::connect)
        socket.use {
            val output = DataOutputStream(it.getOutputStream().buffered())
            output.writeInt(arguments.size + 1)
            for (text in listOf(File("").absolutePath) + arguments) write(output, text)
            output.flush()
            try {
                return receive(DataInputStream(it.getInputStream().buffered()))
            } catch (_: EOFException) {
                throw ProgramCompilationException("The Sora server stopped while it compiled this program, see ${directory.resolve(Protocol.LOG_FILE)}")
            }
        }
    }

    private fun receive(input: DataInputStream): Int {
        while (true) {
            when (input.readByte().toInt()) {
                Protocol.MESSAGE -> System.err.println(read(input))
                Protocol.EXIT -> return input.readInt()
                else -> throw IOException("Unexpected reply from the Sora server")
            }
        }
    }

    private fun connect(): Socket? {
        val file = directory.resolve(Protocol.STATE_FILE)
        if (!file.isFile) return null
        val state = Properties().apply { file.inputStream().use(::load) }
        val port = state.getProperty(Protocol.PORT)?.toIntOrNull() ?: return null
        val token = state.getProperty(Protocol.TOKEN) ?: return null
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), CONNECT_TIMEOUT)
            write(DataOutputStream(socket.getOutputStream()), token)
            socket.soTimeout = CONNECT_TIMEOUT
            if (socket.getInputStream().read() == ACCEPTED) {
                socket.soTimeout = 0
                return socket
            }
        } catch (_: IOException) {
        }
        socket.close()
        return null
    }

    private fun stateDirectory(): File {
        val identity = "${installation.home.canonicalPath}\n${installation.version}".hashCode().toUInt().toString(16)
        return File(System.getProperty("user.home")).resolve(".sora/servers/${installation.version}-$identity")
    }

    companion object {
        const val ACCEPTED = 1
        private const val CONNECT_TIMEOUT = 5000

        fun write(output: DataOutputStream, text: String) {
            val bytes = text.toByteArray()
            output.writeInt(bytes.size)
            output.write(bytes)
        }

        fun read(input: DataInputStream): String = String(ByteArray(input.readInt()).also(input::readFully))
    }
}
