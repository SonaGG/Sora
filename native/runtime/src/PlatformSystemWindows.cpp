#include <windows.h>

#include "Platform.h"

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

NativeText programName() {
    auto* text = reinterpret_cast<const char16_t*>(GetCommandLineW());
    char16_t terminator = *text == '"' ? '"' : ' ';
    if (terminator == '"') ++text;
    size_t length = 0;
    while (text[length] && text[length] != terminator && !(terminator == ' ' && text[length] == '\t')) ++length;
    return {text, length};
}

NativeText environmentVariable(const char16_t* name, char16_t* buffer, size_t capacity) {
    SetLastError(ERROR_SUCCESS);
    auto length = GetEnvironmentVariableW(reinterpret_cast<const wchar_t*>(name), reinterpret_cast<wchar_t*>(buffer), static_cast<DWORD>(capacity));
    if (length >= capacity || (!length && GetLastError() != ERROR_SUCCESS)) return {nullptr, 0};
    return {buffer, length};
}

int processorCount() {
    DWORD_PTR process;
    DWORD_PTR system;
    if (!GetProcessAffinityMask(GetCurrentProcess(), &process, &system)) return 1;
    return __builtin_popcountll(process);
}

uint64_t threadIdentifier() { return GetCurrentThreadId(); }

}
