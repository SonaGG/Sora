package suspensions

interface Source {
    suspend fun next(): Int
}
