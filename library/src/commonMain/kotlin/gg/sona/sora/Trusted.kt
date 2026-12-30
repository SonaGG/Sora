package gg.sona.sora

/**
 * Turns off the ownership check for this body. Callers still rely on its other annotations.
 *
 * Use it for code that is correct for reasons that the check can not see, like `unsafe` in Rust.
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.CONSTRUCTOR, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
@Retention(AnnotationRetention.BINARY)
public annotation class Trusted
