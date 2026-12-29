package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost

class LinuxRuntimeTest : PosixRuntimeTest(ProgramHost.LINUX, newerCpu = "x86-64-v3")
