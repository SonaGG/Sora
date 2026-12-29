package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind

internal class ObjectiveMessage(val selector: String, val encoding: String, val isFactory: Boolean, val consumesReceiver: Boolean) {
    companion object {
        fun of(function: Declaration): ObjectiveMessage? {
            if (function.kind != NodeKind.FUNCTION) return null
            of(function, ObjectiveNames.METHOD)?.let { return it }
            return of(function, ObjectiveNames.FACTORY)
        }

        private fun of(function: Declaration, annotation: String): ObjectiveMessage? {
            val [selector, encoding] = Annotations.texts(function, annotation)?.takeIf { it.size >= 2 } ?: return null
            val isFactory = annotation == ObjectiveNames.FACTORY
            return ObjectiveMessage(selector, encoding, isFactory, Annotations.has(function, ObjectiveNames.CONSUMES_RECEIVER))
        }
    }
}
