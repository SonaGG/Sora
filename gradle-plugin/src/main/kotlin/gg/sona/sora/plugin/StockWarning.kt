package gg.sona.sora.plugin

import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.provider.Provider
import java.io.File

internal class StockWarning(private val home: String) : Action<Task> {
    override fun execute(task: Task) {
        val method = task.javaClass.methods.find { it.name == HOME && it.parameterCount == 0 } ?: return
        val used = (method.invoke(task) as? Provider<*>)?.orNull as? String ?: return
        if (File(used).absoluteFile.normalize() == File(home).absoluteFile.normalize()) return
        task.logger.warn("Sora is not used: the stock compiler in $used links ${task.path}")
    }

    companion object {
        private const val HOME = "getKonanHome"
        private const val LINK = "org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink"

        fun appliesTo(task: Task): Boolean = generateSequence<Class<*>>(task.javaClass) { it.superclass }.any { it.name == LINK }
    }
}
