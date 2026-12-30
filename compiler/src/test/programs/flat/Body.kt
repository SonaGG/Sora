package flat

class Body(var speed: Speed, val start: Speed) {
    fun push(by: Speed) {
        speed = speed + by
    }
}
