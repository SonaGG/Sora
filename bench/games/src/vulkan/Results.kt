@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVarOf
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import vulkan.VK_SUCCESS
import vulkan.VkResult

fun check(result: VkResult) = check(result == VK_SUCCESS) { "Vulkan returned $result" }

fun <T : CPointer<*>> created(create: MemScope.(CPointer<CPointerVarOf<T>>) -> VkResult): T = memScoped {
    val handle = alloc<CPointerVarOf<T>>()
    check(create(handle.ptr))
    checkNotNull(handle.value)
}

fun <T : CPointer<*>> listed(query: (CPointer<UIntVar>, CPointer<CPointerVarOf<T>>?) -> VkResult): List<T> = memScoped {
    val count = alloc<UIntVar>()
    check(query(count.ptr, null))
    val handles = allocArray<CPointerVarOf<T>>(count.value.toInt())
    check(query(count.ptr, handles))
    List(count.value.toInt()) { checkNotNull(handles[it]) }
}
