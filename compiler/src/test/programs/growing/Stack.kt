package growing

class Stack {
    private var numbers = IntArray(2)
    private var names = arrayOfNulls<Any>(1)
    var size = 0
        private set

    fun push(number: Int, name: Any?) {
        if (size == numbers.size) numbers = numbers.copyOf(size * 2)
        if (size >= names.size) names = names.copyOf(names.size + 3)
        numbers[size] = number
        names[size] = name
        size++
    }

    fun pop(): Int = numbers[--size]

    fun sum(): Int = (0..<size).sumOf { numbers[it] }

    fun last(): Any? = names[size - 1]
}
