package gg.sona.sora.fuzz.generate

class FunctionModel(val name: String, val parameters: List<Type>, val result: Type, val order: Int, val isSuspending: Boolean = false) {
    var cost = 1
    var isAbstract = false
}
