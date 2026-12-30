package rejected.classes

import rejected.Handle

class ForgetsBase(handle: Handle, private val other: Handle) : Base(handle) {
    override fun close() = other.close()
}
