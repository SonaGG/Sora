plugins {
    id("sora.kotlin")
    `java-test-fixtures`
}

val driver = configurations.dependencyScope("driver")
val driverPath = configurations.resolvable("driverPath") { extendsFrom(driver.get()) }
val runtime = configurations.dependencyScope("runtime")
val runtimePath = configurations.resolvable("runtimePath") { extendsFrom(runtime.get()) }

dependencies {
    api(project(":codegen"))
    testImplementation(project(":lower"))
    testFixturesApi(project(":lower"))
    driver(project(":native:llvm", "nativeLibrary"))
    runtime(project(":native:runtime", "nativeLibrary"))
}

tasks.test {
    val driverDirectory = driverPath.map { it.singleFile }
    val runtimeDirectory = runtimePath.map { it.singleFile }
    val sysroot = providers.systemProperty("user.home").map { "$it/.konan/dependencies/msys2-mingw-w64-x86_64-2" }
    inputs.files(driverPath, runtimePath)
    jvmArgumentProviders.add {
        listOf(
            "-Dsora.native.dir=${driverDirectory.get()}",
            "-Dsora.runtime.dir=${runtimeDirectory.get()}",
            "-Dsora.sysroot=${sysroot.get()}",
        )
    }
}
