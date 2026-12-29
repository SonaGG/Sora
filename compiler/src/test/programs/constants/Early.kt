package constants

class Early : Base(4) {
    val own = 9

    override fun observe() = own + limit
}
