@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private const val COLLECTED = "This function needs a program without a collector"

internal fun hasCollector(): Boolean = true

internal fun <T : Any> owning(value: T): T = value

@Suppress("UNUSED_PARAMETER")
internal fun reclaim(value: Any): Unit = Unit

@Suppress("UNUSED_PARAMETER")
internal fun readReference(address: Long, index: Int): Any = error(COLLECTED)

@Suppress("UNUSED_PARAMETER")
internal fun writeReference(address: Long, index: Int, value: Any?): Unit = error(COLLECTED)

@Suppress("UNUSED_PARAMETER")
internal fun awaitChange(word: AtomicInt, value: Int): Unit = error(COLLECTED)

@Suppress("UNUSED_PARAMETER")
internal fun wake(word: AtomicInt): Unit = error(COLLECTED)

@Suppress("UNUSED_PARAMETER")
internal fun printText(address: Long, size: Int): Unit = error(COLLECTED)

@Suppress("UNUSED_PARAMETER")
internal fun encodeText(text: String, address: Long): Int = error(COLLECTED)

@Suppress("UNUSED_PARAMETER")
internal fun formatDouble(value: Double, address: Long): Int = error(COLLECTED)

@Suppress("UNUSED_PARAMETER")
internal fun formatFloat(value: Float, address: Long): Int = error(COLLECTED)
