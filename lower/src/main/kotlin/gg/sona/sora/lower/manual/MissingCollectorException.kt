package gg.sona.sora.lower.manual

import gg.sona.sora.lower.RejectedProgramException

class MissingCollectorException internal constructor(uses: CollectorUses) : RejectedProgramException(uses.toString())
