package flat

import kotlin.concurrent.Volatile

class SharedHolder(shared: Shared) {
    @Volatile
    var shared: Shared = shared
}
