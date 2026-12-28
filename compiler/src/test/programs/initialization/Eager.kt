package initialization

@OptIn(ExperimentalStdlibApi::class)
@EagerInitialization
val eager: Int = run {
    isStarted = true
    5
}

val lazy: Int = run {
    isResumed = true
    4
}
