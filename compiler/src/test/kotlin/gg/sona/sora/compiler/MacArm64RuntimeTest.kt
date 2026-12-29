package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost

class MacArm64RuntimeTest : PosixRuntimeTest(ProgramHost.MACOS_ARM64, newerCpu = "apple-m1")
