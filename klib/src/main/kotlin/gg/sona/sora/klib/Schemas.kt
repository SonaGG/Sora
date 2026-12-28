package gg.sona.sora.klib

internal object Schemas {
    const val BASE_FIELD = 1

    private val table: Array<Schema> = build()

    fun initialize() = check(table.size == Message.entries.size)

    operator fun get(message: Int): Schema = table[message]

    operator fun get(message: Message): Schema = table[message.ordinal]

    private fun build(): Array<Schema> {
        val builders = arrayOfNulls<SchemaBuilder>(Message.entries.size)
        val catalog = SchemaCatalog { message, define ->
            check(builders[message.ordinal] == null) { "$message is defined twice" }
            builders[message.ordinal] = SchemaBuilder(message).apply(define)
        }
        ExpressionSchemas.define(catalog)
        CallSchemas.define(catalog)
        DeclarationSchemas.define(catalog)
        ReferenceSchemas.define(catalog)
        val resolve = { message: Int -> checkNotNull(builders[message]) { "${Message.entries[message]} has no schema" } }
        return Array(builders.size) { resolve(it).build(resolve) }
    }
}
