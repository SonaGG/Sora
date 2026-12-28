plugins {
    id("sora.kotlin")
    application
}

val nativeLibrary = configurations.dependencyScope("nativeLibrary")
val nativeLibraryPath = configurations.resolvable("nativeLibraryPath") {
    extendsFrom(nativeLibrary.get())
}

dependencies {
    implementation(project(":codegen"))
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
