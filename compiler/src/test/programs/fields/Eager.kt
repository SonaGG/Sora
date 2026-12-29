@file:OptIn(ExperimentalStdlibApi::class)

package fields

@Suppress("DEPRECATION")
@EagerInitialization
var eager: Shape = Square(6)

val lazyShape: Shape = Circle(eager.area())
