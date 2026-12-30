package gg.sona.sora.lower

class ForbiddenElementException(type: String) :
    RejectedProgramException("NativeBuffer can not store ${type.replace('/', '.')}, because only numbers and value classes without references fit into memory that the collector does not see")
