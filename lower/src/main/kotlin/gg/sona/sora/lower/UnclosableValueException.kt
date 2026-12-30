package gg.sona.sora.lower

class UnclosableValueException(name: String, place: String) :
    RejectedProgramException("$place: `$name` can not be closed automatically, because it is moved or replaced in a lambda that runs as its own function. Close it with close() or use { }.")
