package gg.sona.sora.service

import kotlinx.serialization.Serializable

@Serializable
data class Order(val id: Long, val customer: String, val note: String?, val items: List<Item>, val attributes: Map<String, String>)
