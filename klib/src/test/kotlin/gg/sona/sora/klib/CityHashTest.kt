package gg.sona.sora.klib

import kotlin.test.Test
import kotlin.test.assertEquals

class CityHashTest {
    @Test
    fun matchesKnownSignatures() {
        assertEquals(3409210261493131192, CityHash.of("hashCode(){}"))
        assertEquals(4638265728071529943, CityHash.of("equals(kotlin.Any?){}"))
        assertEquals(-1522858123163872138, CityHash.of("toString(){}"))
    }
}
