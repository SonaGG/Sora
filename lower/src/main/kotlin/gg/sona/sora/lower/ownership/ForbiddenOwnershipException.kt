package gg.sona.sora.lower.ownership

import gg.sona.sora.lower.RejectedProgramException

class ForbiddenOwnershipException(violations: List<String>) : RejectedProgramException(violations.joinToString("\n"))
