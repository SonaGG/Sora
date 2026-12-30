@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.concurrent

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import platform.posix.pthread_cond_init
import platform.posix.pthread_cond_signal
import platform.posix.pthread_cond_tVar
import platform.posix.pthread_cond_wait
import platform.posix.pthread_mutex_init
import platform.posix.pthread_mutex_lock
import platform.posix.pthread_mutex_tVar
import platform.posix.pthread_mutex_unlock

internal class PosixParker : Parker {
    private val mutex = nativeHeap.alloc<pthread_mutex_tVar>()
    private val condition = nativeHeap.alloc<pthread_cond_tVar>()
    private var hasPermit = false

    init {
        pthread_mutex_init(mutex.ptr, null)
        pthread_cond_init(condition.ptr, null)
    }

    override fun park() {
        pthread_mutex_lock(mutex.ptr)
        while (!hasPermit) pthread_cond_wait(condition.ptr, mutex.ptr)
        hasPermit = false
        pthread_mutex_unlock(mutex.ptr)
    }

    override fun unpark() {
        pthread_mutex_lock(mutex.ptr)
        hasPermit = true
        pthread_cond_signal(condition.ptr)
        pthread_mutex_unlock(mutex.ptr)
    }
}
