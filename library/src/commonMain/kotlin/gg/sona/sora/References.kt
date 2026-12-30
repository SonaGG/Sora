@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal fun addReference(count: AtomicInt, change: Int): Int = count.fetchAndAdd(change)
