package ownership.porting

class PipelineBuilder {
    private var first = "default"
    private var second: String? = null

    fun first(name: String): PipelineBuilder {
        first = name
        return this
    }

    fun second(name: String) = apply { second = name }

    fun build(): Pipeline = Pipeline(Resource(first), second?.let { Resource(it) })
}
