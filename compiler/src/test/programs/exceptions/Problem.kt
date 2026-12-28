package exceptions

class Problem(message: String, val code: Int, cause: Throwable? = null) : Exception(message, cause)
