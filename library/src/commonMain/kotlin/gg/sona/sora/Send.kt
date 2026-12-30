package gg.sona.sora

/**
 * The value can move to another thread.
 *
 * Sora works this out for numbers, strings, enums, owned classes and final classes that can not change. Mark other classes when
 * they are safe. The mark is trusted.
 *
 * @see Sync
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.TYPE_PARAMETER, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.BINARY)
public annotation class Send
