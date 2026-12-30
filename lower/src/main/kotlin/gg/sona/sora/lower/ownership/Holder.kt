package gg.sona.sora.lower.ownership

internal enum class Holder(val text: String, val advice: String) {
    JOB("a job", "Use it after the jobs ended."),
    LOCK("a lock", "Use it after the lambda that holds the lock."),
}
