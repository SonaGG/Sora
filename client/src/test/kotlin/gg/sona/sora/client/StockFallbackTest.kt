package gg.sona.sora.client

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StockFallbackTest {
    @Test
    fun programsWithoutACollectorRefuseTheStockCompiler() {
        assertTrue(StockFallback.isRefused(listOf("-opt", "-Xbinary=gc=noop")))
        assertTrue(StockFallback.isRefused(listOf("-Xbinary=smallBinary=true, gc = NOOP")))
    }

    @Test
    fun otherProgramsMayUseTheStockCompiler() {
        assertFalse(StockFallback.isRefused(listOf("-opt", "-Xbinary=gc=pmcs")))
        assertFalse(StockFallback.isRefused(listOf("gc=noop")))
    }
}
