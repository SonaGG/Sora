package gg.sona.sora.service

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing

fun main(arguments: Array<String>) {
    val port = arguments.firstOrNull()?.toInt() ?: 18080
    embeddedServer(CIO, port, "127.0.0.1") {
        install(ContentNegotiation) { json() }
        routing {
            get("/text") { call.respondText("ready") }
            get("/orders/{id}") { call.respond(Catalog.order(checkNotNull(call.parameters["id"]).toLong())) }
            post("/receipts") { call.respond(Pricing.receipt(call.receive<Order>())) }
        }
    }.start(wait = true)
}
