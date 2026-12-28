package gg.sona.sora.klib

internal fun interface SchemaCatalog {
    fun add(message: Message, define: SchemaBuilder.() -> Unit)
}
