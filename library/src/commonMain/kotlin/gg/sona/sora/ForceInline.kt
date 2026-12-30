package gg.sona.sora

/**
 * Copies this function into every caller in release builds of Sora.
 *
 * Functions that suspend or call themselves are not inlined, and the build warns about them. The optimizer already inlines small
 * functions, so use this only after a measurement.
 *
 * @see NeverInline
 */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
@Retention(AnnotationRetention.BINARY)
public annotation class ForceInline
