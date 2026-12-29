package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost

class WindowsRuntimeTest : RuntimeTest(ProgramHost.WINDOWS, newerCpu = "x86-64-v3")
