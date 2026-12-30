package gg.sona.sora.plugin

import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

internal abstract class InstallCommand @Inject constructor(private val processes: ExecOperations) : ValueSource<Boolean, InstallCommand.Parameters> {
    interface Parameters : ValueSourceParameters {
        val command: ListProperty<String>
        val result: Property<String>
    }

    override fun obtain(): Boolean {
        if (!File(parameters.result.get()).exists()) processes.exec { it.commandLine(parameters.command.get()) }
        return true
    }
}
