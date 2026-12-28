package gg.sona.sora.lower

enum class ForeignAbi(internal val convention: ForeignConvention) {
    WINDOWS_X64(WindowsConvention),
    SYSTEM_V_X64(SystemVConvention),
}
