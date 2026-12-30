package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.lower.LineTable
import gg.sona.sora.lower.ownership.Site

internal class Place(private val lines: LineTable, val function: String, private val caller: Site?, private val isForeign: Boolean) {
    private var last = 0

    fun site(offset: Int): Site {
        if (offset >= 0) last = offset
        return Site(lines.path, lines.line(last), lines.column(last), function, caller, isForeign)
    }
}
