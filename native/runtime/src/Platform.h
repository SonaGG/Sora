#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

void* reserveLow(size_t size, uintptr_t limit);
bool commit(void* address, size_t size);
void decommit(void* address, size_t size);
void writeOutput(const char* text, size_t length);
void writeError(const char* text, size_t length);
[[noreturn]] void exitProcess(int code);
[[noreturn]] void fail(const char* message);

struct ByteRange {
    const uint8_t* begin;
    const uint8_t* end;
};

ByteRange stackMapSection();
#ifdef _WIN32
constexpr bool kExpandsNewlines = true;
#else
constexpr bool kExpandsNewlines = false;
#endif

uintptr_t imageEnd();
int64_t monotonicNanoseconds();

}
