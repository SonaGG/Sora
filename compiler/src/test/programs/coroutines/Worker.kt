package coroutines

interface Worker<T> {
    suspend fun work(input: T): T

    suspend fun twice(input: T): T = work(work(input))
}
