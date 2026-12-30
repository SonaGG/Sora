package gg.sona.sora

/**
 * Keeps this function out of its callers.
 *
 * This is useful for code that rarely runs, and to see the function by its name in a profile.
 *
 * @see ForceInline
 */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
@Retention(AnnotationRetention.BINARY)
public annotation class NeverInline
