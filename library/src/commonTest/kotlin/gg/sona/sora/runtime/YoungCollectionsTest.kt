package gg.sona.sora.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class YoungCollectionsTest {
    @Test
    fun otherRuntimesReportNothing() {
        assertFalse(YoungCollections.isSupported)
        assertEquals(0, YoungCollections.count)
        assertEquals(0, YoungCollections.allocatedBytes)
    }
}
