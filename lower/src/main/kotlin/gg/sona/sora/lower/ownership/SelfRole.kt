package gg.sona.sora.lower.ownership

internal enum class SelfRole(val mode: Mode) {
    READER(Mode.SHARED),
    WRITER(Mode.EXCLUSIVE),
    CONSUMER(Mode.OWNED),
    CLOSER(Mode.OWNED),
    CONSTRUCTOR(Mode.EXCLUSIVE),
}
