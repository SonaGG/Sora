plugins {
    kotlin("multiplatform") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
}

kotlin {
    val target = providers.gradleProperty("target").orNull
    val isArm = if (target == null) System.getProperty("os.arch") in setOf("aarch64", "arm64") else target == "macos_arm64"
    val compose = if (isArm) "1.13.0" else "1.10.3"
    val host = if (isArm) macosArm64("host") else macosX64("host")
    host.binaries.executable {
        entryPoint = "window.main"
        baseName = "window"
    }

    sourceSets.commonMain.dependencies {
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
        implementation("org.jetbrains.compose.ui:ui:$compose")
        implementation("org.jetbrains.compose.foundation:foundation:$compose")
    }
}


tasks.register("klibs") {
    val compilation = kotlin.targets.getByName("host").compilations.getByName("main")
    val klibs = files(compilation.output.classesDirs, compilation.compileDependencyFiles)
    val list = layout.buildDirectory.file("klibs.txt")
    inputs.files(klibs)
    outputs.file(list)
    doLast { list.get().asFile.writeText(klibs.files.joinToString("\n", postfix = "\n") { it.path }) }
}
