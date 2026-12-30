package gg.sona.sora

/**
 * Marks a borrow that can change the value. On a function it applies to `this`.
 *
 * Nothing else can use the value during the call. Setters of owned classes are exclusive without this annotation.
 *
 * @see Borrowed
 */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.BINARY)
public annotation class Exclusive
