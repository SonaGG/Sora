plugins {
    id("sora.kotlin")
}

tasks.test {
    jvmArgs("-XX:ActiveProcessorCount=4")
    testLogging.showStandardStreams = true
}
