package gg.sona.sora.mir

class SourceTable {
    val scopes = IntBuffer()
    val positions = IntBuffer()

    init {
        position(0, 0, 0)
    }

    fun scope(name: Int, file: Int, call: Int): Int {
        val scope = scopes.size / SCOPE_WORDS
        scopes.add(name)
        scopes.add(file)
        scopes.add(0)
        scopes.add(call)
        return scope
    }

    fun declare(scope: Int, line: Int) {
        scopes[scope * SCOPE_WORDS + 2] = line
    }

    fun position(scope: Int, line: Int, column: Int): Int {
        val last = positions.size - POSITION_WORDS
        if (last >= 0 && positions[last] == scope && positions[last + 1] == line && positions[last + 2] == column) return last / POSITION_WORDS
        positions.add(scope)
        positions.add(line)
        positions.add(column)
        return last / POSITION_WORDS + 1
    }

    companion object {
        const val SCOPE_WORDS = 4
        const val POSITION_WORDS = 3
    }
}
