package gg.sona.sora.lower.ownership

internal data class Hold(val holder: Cell, val loan: Loan, val site: Site, val user: Holder)
