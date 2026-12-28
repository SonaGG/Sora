package gg.sona.sora.games.world

class ComponentStore<T : Any> {
    private val components = ArrayList<T?>()

    operator fun get(entity: Int): T? = components.getOrNull(entity)

    fun require(entity: Int): T = checkNotNull(components[entity]) { "Entity $entity lacks a component" }

    operator fun set(entity: Int, component: T) {
        while (components.size <= entity) components.add(null)
        components[entity] = component
    }

    fun remove(entity: Int) {
        if (entity < components.size) components[entity] = null
    }

    inline fun forEach(action: (Int, T) -> Unit) {
        for (entity in 0 until size) action(entity, get(entity) ?: continue)
    }

    val size get() = components.size
}
