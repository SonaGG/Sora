plugins {
    id("sora.library")
    `java-test-fixtures`
}

val driver = configurations.dependencyScope("driver")
val driverPath = configurations.resolvable("driverPath") { extendsFrom(driver.get()) }
val runtime = configurations.dependencyScope("runtime")
val runtimePath = configurations.resolvable("runtimePath") { extendsFrom(runtime.get()) }

val library = components["java"] as AdhocComponentWithVariants
for (variant in listOf("testFixturesApiElements", "testFixturesRuntimeElements")) library.withVariantsFromConfiguration(configurations[variant]) { skip() }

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
    inputs.files(driverPath, runtimePath)
    jvmArgumentProviders.add {
        listOf(
            "-Dsora.native.dir=${driverDirectory.get()}",
            "-Dsora.runtime.dir=${runtimeDirectory.get()}",
        )
    }
}
