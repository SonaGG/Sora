package gg.sona.sora.concurrent

internal class Task(val group: JobGroup, private val action: () -> Unit) {
    fun run() {
        group.run(action)
        group.finish()
    }
}
