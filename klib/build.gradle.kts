plugins {
    id("sora.library")
}

tasks.test {
    jvmArgs("-XX:ActiveProcessorCount=4")
    testLogging.showStandardStreams = true
}
