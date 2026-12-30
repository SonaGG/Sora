package gg.sona.sora

/**
 * Several threads can use the value at the same time.
 *
 * Sora works this out for numbers, strings, enums, owned classes and final classes that can not change. Mark other classes when
 * they are safe. The mark is trusted.
 *
 * @see Send
 * @see Mutex
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.TYPE_PARAMETER, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.BINARY)
public annotation class Sync
