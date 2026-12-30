package gg.sona.sora.concurrent

import gg.sona.sora.reclaim

internal class Task(val group: JobGroup, private val action: () -> Unit, private val isReclaimed: Boolean) {
    var next: Task? = null
    var previous: Task? = null

    fun run() {
        group.run(action)
        if (isReclaimed) reclaim(action)
        group.finish()
        reclaim(this)
    }
}
