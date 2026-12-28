#include <windows.h>

#include <psapi.h>

#include "Platform.h"
#include "String.h"

namespace sora {

namespace {

constexpr int64_t kUnixEpoch = 116444736000000000;
constexpr int64_t kNanosecondsPerTick = 100;

}

int64_t systemNanoseconds() {
    FILETIME time;
    GetSystemTimePreciseAsFileTime(&time);
    auto ticks = static_cast<int64_t>(static_cast<uint64_t>(time.dwHighDateTime) << 32 | time.dwLowDateTime);
    return (ticks - kUnixEpoch) * kNanosecondsPerTick;
}

String* programName() {
    auto* text = reinterpret_cast<const char16_t*>(GetCommandLineW());
    char16_t terminator = *text == '"' ? '"' : ' ';
    if (terminator == '"') ++text;
    size_t length = 0;
    while (text[length] && text[length] != terminator && !(terminator == ' ' && text[length] == '\t')) ++length;
    return String::fromUnits(text, length);
}

String* processorLimit() {
    constexpr DWORD kCapacity = 64;
    char16_t buffer[kCapacity];
    SetLastError(ERROR_SUCCESS);
    auto length = GetEnvironmentVariableW(L"KOTLIN_NATIVE_AVAILABLE_PROCESSORS", reinterpret_cast<wchar_t*>(buffer), kCapacity);
    if (length >= kCapacity || (!length && GetLastError() != ERROR_SUCCESS)) return nullptr;
    return String::fromUnits(buffer, length);
}

int processorCount() {
    DWORD_PTR process;
    DWORD_PTR system;
    if (!GetProcessAffinityMask(GetCurrentProcess(), &process, &system)) return 1;
    return __builtin_popcountll(process);
}

int64_t peakResidentBytes() {
    PROCESS_MEMORY_COUNTERS counters;
    return K32GetProcessMemoryInfo(GetCurrentProcess(), &counters, sizeof(counters)) ? static_cast<int64_t>(counters.PeakWorkingSetSize) : 0;
}

uint64_t threadIdentifier() { return GetCurrentThreadId(); }

}
