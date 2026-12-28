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
ByteRange traceSection();
size_t captureFrames(uintptr_t* addresses, size_t capacity);
#ifdef _WIN32
constexpr bool kExpandsNewlines = true;
#else
constexpr bool kExpandsNewlines = false;
#endif

uintptr_t imageEnd();
int64_t monotonicNanoseconds();
int64_t systemNanoseconds();

void* allocateNative(size_t size);
void* resizeNative(void* memory, size_t size);
void freeNative(void* memory);

constexpr ptrdiff_t kReadFailed = -1;
ptrdiff_t readInput(uint8_t* buffer, size_t capacity);
bool fillRandom(uint8_t* bytes, size_t count);

struct NativeText {
    const char16_t* units;
    size_t length;
};

NativeText programName();
NativeText environmentVariable(const char16_t* name, char16_t* buffer, size_t capacity);
int processorCount();
uint64_t threadIdentifier();

}
