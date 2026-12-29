package gg.sona.sora.link

internal enum class LinuxMachine(val gnuTriple: String, val toolchain: String, val emulation: String, val loader: String) {
    X64(
        gnuTriple = "x86_64-unknown-linux-gnu",
        toolchain = "x86_64-unknown-linux-gnu-gcc-8.3.0-glibc-2.19-kernel-4.9-2",
        emulation = "elf_x86_64",
        loader = "/lib64/ld-linux-x86-64.so.2",
    ),
    ARM64(
        gnuTriple = "aarch64-unknown-linux-gnu",
        toolchain = "aarch64-unknown-linux-gnu-gcc-8.3.0-glibc-2.25-kernel-4.9-2",
        emulation = "aarch64linux",
        loader = "/lib/ld-linux-aarch64.so.1",
    ),
}
