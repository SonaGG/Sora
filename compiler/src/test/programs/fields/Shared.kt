package fields

var replaced: Shape = Square(6)

val derived: Shape = Circle(replaced.area())
