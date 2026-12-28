plugins {
    id("sora.kotlin")
    application
}

val nativeLibrary = configurations.dependencyScope("nativeLibrary")
val nativeLibraryPath = configurations.resolvable("nativeLibraryPath") {
    extendsFrom(nativeLibrary.get())
}

val runtime = configurations.dependencyScope("runtime")
val runtimePath = configurations.resolvable("runtimePath") { extendsFrom(runtime.get()) }

dependencies {
    implementation(project(":codegen"))
    implementation(testFixtures(project(":link")))
    implementation(project(":link"))
    runtime(project(":native:runtime", "nativeLibrary"))
    nativeLibrary(project(":native:llvm", "nativeLibrary"))
}

application {
    mainClass = "gg.sona.sora.bench.CodegenBenchmark"
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

tasks.named<JavaExec>("run") {
    val library = nativeLibraryPath.map { it.singleFile }
    inputs.files(nativeLibraryPath)
    jvmArgumentProviders.add { listOf("-Dsora.native.dir=${library.get()}") }
}

tasks.register<JavaExec>("buildTrees") {
    val library = nativeLibraryPath.map { it.singleFile }
    val runtimeDirectory = runtimePath.map { it.singleFile }
    val dependencies = providers.systemProperty("user.home").map { "$it/.konan/dependencies" }
    val target = providers.gradleProperty("target").orElse("WINDOWS_X64")
    val output = layout.buildDirectory.file(target.map { if (it.startsWith("WINDOWS")) "compare/sora.exe" else "compare/sora-${it.lowercase()}" })
    val iterations = providers.gradleProperty("iterations").orElse("12")
    inputs.files(nativeLibraryPath, runtimePath)
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "gg.sona.sora.bench.TreesExecutable"
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    argumentProviders.add {
        listOf(library.get().path, runtimeDirectory.get().path, dependencies.get(), output.get().asFile.path, iterations.get(), target.get())
    }
}
