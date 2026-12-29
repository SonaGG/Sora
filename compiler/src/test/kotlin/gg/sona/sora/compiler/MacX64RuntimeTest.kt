package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost

class MacX64RuntimeTest : PosixRuntimeTest(ProgramHost.MACOS_X64, newerCpu = "westmere")
