@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cstr
import kotlinx.cinterop.get
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import vulkan.*

class Pipeline(private val device: Device, shaders: String, private val format: VkFormat) : AutoCloseable {
    private val modules = listOf("vert", "frag").map { load("$shaders/quad.$it.spv") }

    val layout = created { target ->
        val range = alloc<VkPushConstantRange> {
            stageFlags = VK_SHADER_STAGE_VERTEX_BIT
            size = CONSTANTS_SIZE
        }
        val information = alloc<VkPipelineLayoutCreateInfo> {
            sType = VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO
            pushConstantRangeCount = 1u
            pPushConstantRanges = range.ptr
        }
        vkCreatePipelineLayout(device.handle, information.ptr, null, target)
    }

    val handle = created { target ->
        val formats = allocArray<UIntVar>(1) { _: Int -> value = this@Pipeline.format }
        val rendering = alloc<VkPipelineRenderingCreateInfo> {
            sType = VK_STRUCTURE_TYPE_PIPELINE_RENDERING_CREATE_INFO
            colorAttachmentCount = 1u
            pColorAttachmentFormats = formats
        }
        val information = alloc<VkGraphicsPipelineCreateInfo> {
            sType = VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO
            pNext = rendering.ptr
            stageCount = 2u
            pStages = stages()
            pVertexInputState = vertexInput().ptr
            pInputAssemblyState = alloc<VkPipelineInputAssemblyStateCreateInfo> {
                sType = VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO
                topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST
            }.ptr
            pViewportState = alloc<VkPipelineViewportStateCreateInfo> {
                sType = VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO
                viewportCount = 1u
                scissorCount = 1u
            }.ptr
            pRasterizationState = alloc<VkPipelineRasterizationStateCreateInfo> {
                sType = VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO
                lineWidth = 1f
            }.ptr
            pMultisampleState = alloc<VkPipelineMultisampleStateCreateInfo> {
                sType = VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO
                rasterizationSamples = VK_SAMPLE_COUNT_1_BIT
            }.ptr
            pColorBlendState = blending().ptr
            pDynamicState = dynamicState().ptr
            layout = this@Pipeline.layout
        }
        vkCreateGraphicsPipelines(device.handle, null, 1u, information.ptr, null, target)
    }

    override fun close() {
        vkDestroyPipeline(device.handle, handle, null)
        vkDestroyPipelineLayout(device.handle, layout, null)
        modules.forEach { vkDestroyShaderModule(device.handle, it, null) }
    }

    private fun load(path: String): VkShaderModule {
        val bytes = readFile(path)
        return created { target ->
            val information = alloc<VkShaderModuleCreateInfo> {
                sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO
                codeSize = bytes.size.toULong()
                pCode = bytes.refTo(0).getPointer(memScope).reinterpret()
            }
            vkCreateShaderModule(device.handle, information.ptr, null, target)
        }
    }

    private fun MemScope.stages() = allocArray<VkPipelineShaderStageCreateInfo>(2) { index: Int ->
        sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO
        stage = if (index == 0) VK_SHADER_STAGE_VERTEX_BIT else VK_SHADER_STAGE_FRAGMENT_BIT
        module = modules[index]
        pName = "main".cstr.getPointer(this@stages)
    }

    private fun MemScope.vertexInput(): VkPipelineVertexInputStateCreateInfo {
        val inputs = allocArray<VkVertexInputAttributeDescription>(ATTRIBUTES.size) { index: Int ->
            location = index.toUInt()
            format = ATTRIBUTES[index].first
            offset = ATTRIBUTES[index].second
        }
        val source = alloc<VkVertexInputBindingDescription> {
            stride = InstanceWriter.STRIDE.toUInt()
            inputRate = VK_VERTEX_INPUT_RATE_INSTANCE
        }
        return alloc {
            sType = VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO
            vertexBindingDescriptionCount = 1u
            pVertexBindingDescriptions = source.ptr
            vertexAttributeDescriptionCount = ATTRIBUTES.size.toUInt()
            pVertexAttributeDescriptions = inputs
        }
    }

    private fun MemScope.blending(): VkPipelineColorBlendStateCreateInfo {
        val target = alloc<VkPipelineColorBlendAttachmentState> { colorWriteMask = 15u }
        return alloc {
            sType = VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO
            attachmentCount = 1u
            pAttachments = target.ptr
        }
    }

    private fun MemScope.dynamicState(): VkPipelineDynamicStateCreateInfo {
        val states = allocArray<UIntVar>(2) { index: Int -> value = if (index == 0) VK_DYNAMIC_STATE_VIEWPORT else VK_DYNAMIC_STATE_SCISSOR }
        return alloc {
            sType = VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO
            dynamicStateCount = 2u
            pDynamicStates = states
        }
    }

    companion object {
        const val CONSTANTS_SIZE = 32u
        private val ATTRIBUTES = listOf(
            VK_FORMAT_R32G32_SFLOAT to 0u,
            VK_FORMAT_R32G32_SFLOAT to 8u,
            VK_FORMAT_R32_SFLOAT to 16u,
            VK_FORMAT_R8G8B8A8_UNORM to 20u,
        )
    }
}
