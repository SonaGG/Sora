plugins {
    id("flint.kotlin")
}

val nativeLibrary = configurations.dependencyScope("nativeLibrary")
val nativeLibraryPath = configurations.resolvable("nativeLibraryPath") {
    extendsFrom(nativeLibrary.get())
}

dependencies {
    api(project(":mir"))
    nativeLibrary(project(":native:llvm", "nativeLibrary"))
}

tasks.test {
    val library = nativeLibraryPath.map { it.singleFile }
    inputs.files(nativeLibraryPath)
    jvmArgumentProviders.add { listOf("-Dflint.native.dir=${library.get()}") }
}
