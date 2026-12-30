package gg.sona.sora.concurrent

internal interface Parker {
    fun park()

    fun unpark()
}
