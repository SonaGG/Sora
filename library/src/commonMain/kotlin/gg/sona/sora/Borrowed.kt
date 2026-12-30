package gg.sona.sora

/**
 * Marks a value that is used for a while but not owned.
 *
 * - On a parameter: the function uses the value only while it runs, and neither keeps nor closes it.
 * - On a function or getter: the result belongs to an argument or to `this`, and ends with it.
 * - On a class: its objects hold borrows, so they can not be stored or outlive what they borrow.
 *
 * Borrows can be read and passed on as borrows. They can not be stored, captured by a lambda that can run later, or used after a
 * suspension point.
 *
 * @see Exclusive
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.BINARY)
public annotation class Borrowed
