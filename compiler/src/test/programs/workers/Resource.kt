@file:OptIn(ExperimentalNativeApi::class)

package workers

import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.createCleaner

class Resource {
    val cleaner = createCleaner(5) { Shared.cleanups.addAndGet(it) }
}
