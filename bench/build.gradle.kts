plugins {
    id("flint.kotlin")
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
    mainClass = "flint.bench.CodegenBenchmark"
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

tasks.named<JavaExec>("run") {
    val library = nativeLibraryPath.map { it.singleFile }
    inputs.files(nativeLibraryPath)
    jvmArgumentProviders.add { listOf("-Dflint.native.dir=${library.get()}") }
}
