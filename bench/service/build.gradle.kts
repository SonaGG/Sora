plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvm()
    listOf(mingwX64(), linuxX64()).forEach { target ->
        target.binaries.executable {
            entryPoint = "gg.sona.sora.service.main"
            baseName = "service"
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.ktor.server.cio)
            implementation(libs.ktor.server.content.negotiation)
            implementation(libs.ktor.serialization.json)
        }
    }
}

tasks.register("jvmClasspath") {
    val compilation = kotlin.jvm().compilations.getByName("main")
    dependsOn(compilation.compileTaskProvider)
    val files = compilation.output.allOutputs + compilation.runtimeDependencyFiles
    val output = layout.buildDirectory.file("jvm.classpath")
    outputs.file(output)
    doLast { output.get().asFile.writeText(files.files.joinToString(File.pathSeparator)) }
}
