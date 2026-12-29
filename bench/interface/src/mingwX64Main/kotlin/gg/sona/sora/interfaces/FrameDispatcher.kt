package gg.sona.sora.interfaces

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.channels.Channel
import kotlin.coroutines.CoroutineContext

class FrameDispatcher : CoroutineDispatcher() {
    private val tasks = Channel<Runnable>(Channel.UNLIMITED)

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        tasks.trySend(block)
    }

    fun drain() {
        while (true) (tasks.tryReceive().getOrNull() ?: return).run()
    }
}
