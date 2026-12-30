package gg.sona.sora

/**
 * On a class: every value has one owner, which closes it exactly once or passes it on. On a function: the caller owns the result.
 *
 * An owned class needs a `close()`. Assigning a value to another variable, returning it, storing it in a field of an owned class
 * and passing it to a parameter move it, and the old variable can not be used afterwards. Sora refuses to build programs where a
 * path neither closes nor moves the value. The annotation changes nothing in the program: every `close()` is in the source.
 *
 * Other compilers ignore the annotation.
 *
 * ```kotlin
 * @Owned
 * class Texture(val id: Int) : AutoCloseable {
 *     override fun close() = release(id)
 * }
 * ```
 *
 * @see Borrowed
 * @see Consumes
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.BINARY)
public annotation class Owned
