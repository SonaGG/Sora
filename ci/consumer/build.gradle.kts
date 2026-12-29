plugins {
    kotlin("jvm") version "2.5.0"
    application
}

val version = providers.gradleProperty("sora.version").get()
val distributions = configurations.create("distributions")

dependencies {
    implementation("gg.sona:sora-compiler:$version")
    distributions("gg.sona:sora-distribution:$version:linux-x64@tar.gz")
    distributions("gg.sona:sora-distribution:$version:windows-x64@zip")
}

application { mainClass = "consumer.Main" }

tasks.named<JavaExec>("run") {
    inputs.files(distributions)
    args(version)
    argumentProviders.add { distributions.files.map(File::getPath) }
}
