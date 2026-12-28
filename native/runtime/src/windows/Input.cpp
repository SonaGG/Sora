#include <windows.h>

#include "CodeUnits.h"
#include "Platform.h"

namespace sora {

namespace {

constexpr DWORD kConsoleUnits = 1024;
constexpr size_t kBytesPerUnit = 3;
constexpr wchar_t kEndOfInput = 0x1A;

ptrdiff_t readConsole(HANDLE input, uint8_t* buffer, size_t capacity) {
    wchar_t units[kConsoleUnits + 1];
    size_t limit = capacity / kBytesPerUnit - 1;
    DWORD count;
    if (!ReadConsoleW(input, units, limit < kConsoleUnits ? static_cast<DWORD>(limit) : kConsoleUnits, &count, nullptr)) return kReadFailed;
    if (!count || units[0] == kEndOfInput) return 0;
    if (isHighSurrogate(units[count - 1])) {
        DWORD extra;
        if (ReadConsoleW(input, units + count, 1, &extra, nullptr)) count += extra;
    }
    return WideCharToMultiByte(CP_UTF8, 0, units, static_cast<int>(count), reinterpret_cast<char*>(buffer), static_cast<int>(capacity),
                               nullptr, nullptr);
}

}

ptrdiff_t readInput(uint8_t* buffer, size_t capacity) {
    auto input = GetStdHandle(STD_INPUT_HANDLE);
    DWORD mode;
    if (GetConsoleMode(input, &mode)) return readConsole(input, buffer, capacity);
    DWORD count;
    if (ReadFile(input, buffer, static_cast<DWORD>(capacity), &count, nullptr)) return static_cast<ptrdiff_t>(count);
    return GetLastError() == ERROR_BROKEN_PIPE ? 0 : kReadFailed;
}

}
