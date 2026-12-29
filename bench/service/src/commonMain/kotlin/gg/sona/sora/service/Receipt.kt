package gg.sona.sora.service

import kotlinx.serialization.Serializable

@Serializable
data class Receipt(val order: Long, val lines: List<String>, val quantity: Int, val cents: Long, val discount: Double)
