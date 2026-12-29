package gg.sona.sora.client

object Protocol {
    const val SUCCESS = 0
    const val FAILURE = 1
    const val UNSUPPORTED = 3

    const val MESSAGE = 1
    const val EXIT = 2

    const val STATE_FILE = "server.properties"
    const val LOCK_FILE = "server.lock"
    const val LOG_FILE = "server.log"
    const val PORT = "port"
    const val TOKEN = "token"
}
