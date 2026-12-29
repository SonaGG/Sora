pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven {
            url = uri(providers.gradleProperty("sora.repository").get())
            content { includeGroup("gg.sona") }
        }
    }
}

rootProject.name = "consumer"
