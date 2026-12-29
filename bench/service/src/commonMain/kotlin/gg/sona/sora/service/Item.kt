package gg.sona.sora.service

import kotlinx.serialization.Serializable

@Serializable
data class Item(val sku: String, val title: String, val quantity: Int, val cents: Long, val tags: List<String>)
