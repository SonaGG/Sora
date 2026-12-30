package gg.sona.sora.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

@CacheableTask
abstract class CodeRulesTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val documentedSources: ConfigurableFileCollection

    @get:OutputFile
    abstract val marker: RegularFileProperty

    @TaskAction
    fun check() {
        val violations = sources.files.sorted().flatMap { violationsIn(it, allowsDocumentation = false) } +
            documentedSources.files.sorted().flatMap { violationsIn(it, allowsDocumentation = true) }
        if (violations.isNotEmpty()) throw GradleException(violations.joinToString("\n", "Code rules violated:\n"))
        marker.get().asFile.writeText("ok")
    }

    private fun violationsIn(file: File, allowsDocumentation: Boolean): List<String> {
        val text = file.readText()
        val violations = CommentScanner(text, allowsDocumentation).commentLines().mapTo(mutableListOf()) { "$file:$it: comment" }
        val lineCount = text.lineSequence().count()
        if (lineCount > MAX_LINES) violations += "$file: $lineCount lines, limit is $MAX_LINES"
        if (file.extension == "kt") {
            val typeCount = text.lineSequence().count(TOP_LEVEL_TYPE::containsMatchIn)
            if (typeCount > 1) violations += "$file: $typeCount top-level types, limit is 1"
        }
        return violations
    }

    private companion object {
        const val MAX_LINES = 300
        val TOP_LEVEL_TYPE = Regex("""^(?:[a-z]+ )*(?:class|interface|object|typealias) \w""")
    }
}
