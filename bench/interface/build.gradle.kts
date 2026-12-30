plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.desktop.native.bridge)
}

kotlin {
    jvm()
    mingwX64 {
        binaries.executable {
            entryPoint = "gg.sona.sora.interfaces.main"
            baseName = "interface"
        }
    }
    macosArm64()

    sourceSets {
        commonMain.dependencies {
            val version = composeDesktopNative.compose
            implementation("org.jetbrains.compose.runtime:runtime:${composeDesktopNative.composeRuntime}")
            implementation("org.jetbrains.compose.ui:ui:$version")
            implementation("org.jetbrains.compose.foundation:foundation:$version")
            implementation("org.jetbrains.compose.foundation:foundation-layout:$version")
            implementation("org.jetbrains.compose.animation:animation:$version")
            implementation(libs.kotlinx.coroutines.core)
        }
        nativeMain.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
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

tasks.register("klibs") {
    val compilation = kotlin.targets.getByName("macosArm64").compilations.getByName("main")
    val klibs = files(compilation.output.classesDirs, compilation.compileDependencyFiles)
    val list = layout.buildDirectory.file("klibs.txt")
    inputs.files(klibs)
    outputs.file(list)
    doLast { list.get().asFile.writeText(klibs.files.joinToString("\n", postfix = "\n") { it.path }) }
}
