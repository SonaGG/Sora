package gg.sona.sora

/**
 * Forbids allocating on the managed heap in this function and in everything it calls.
 *
 * Release builds of Sora check this after all optimizations. They fail with the position of the allocation and the calls that
 * lead to it. Debug builds and other compilers ignore the annotation.
 *
 * - Objects are allowed when the optimizer removes them. Arrays never are.
 * - A function that the program never calls is not checked.
 * - Code that always ends in an exception that leaves the function may allocate, such as the message of [require].
 * - Foreign functions are trusted.
 *
 * ```kotlin
 * @NoAllocation
 * fun length(v: Vec3): Float = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
 * ```
 */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
@Retention(AnnotationRetention.BINARY)
public annotation class NoAllocation
