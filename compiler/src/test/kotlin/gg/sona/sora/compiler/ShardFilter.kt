package gg.sona.sora.compiler

import org.junit.platform.engine.FilterResult
import org.junit.platform.engine.TestDescriptor
import org.junit.platform.engine.support.descriptor.MethodSource
import org.junit.platform.launcher.PostDiscoveryFilter
import kotlin.jvm.optionals.getOrNull

class ShardFilter : PostDiscoveryFilter {
    private val shard = System.getProperty("sora.test.shard")?.split('/')?.map(String::toInt)

    override fun apply(descriptor: TestDescriptor): FilterResult {
        val (number, count) = shard ?: return FilterResult.included("no shard was chosen")
        val isMethod = descriptor.source.getOrNull() is MethodSource
        return FilterResult.includedIf(!isMethod || descriptor.uniqueId.toString().hashCode().mod(count) == number - 1)
    }
}
