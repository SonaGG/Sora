package gg.sona.sora

/**
 * The function becomes the owner of the argument and has to close it or pass it on. On a function it applies to `this`.
 *
 * Parameters with an owned type already take ownership unless they are [Borrowed] or [Exclusive].
 */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.BINARY)
public annotation class Consumes
