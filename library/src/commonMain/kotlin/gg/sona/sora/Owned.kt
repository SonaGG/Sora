package gg.sona.sora

/**
 * On a class: every value has one owner, which closes it exactly once or passes it on. On a function: the caller owns the result.
 *
 * An owned class needs a `close()`. Assigning a value to another variable, returning it, storing it in a field of an owned class
 * and passing it to a parameter move it, and the old variable can not be used afterwards. A variable or parameter that still
 * owns its value closes it at the end of its block, also when an exception leaves the block. Storing a new value in a field
 * closes the old one. Sora refuses to build programs where a value without a variable is neither closed nor moved.
 *
 * Other compilers ignore the annotation, and only a written `close()` or `use { }` closes the value there.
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
