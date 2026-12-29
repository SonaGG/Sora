package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost

class LinuxArm64RuntimeTest : PosixRuntimeTest(ProgramHost.LINUX_ARM64, newerCpu = "neoverse-n1")
