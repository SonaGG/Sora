package promotion

class Refusal(val code: Int, val weight: Int) : RuntimeException("refused $code")
