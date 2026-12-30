#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

void* reserve(size_t size);
void* reserveLow(size_t size, uintptr_t limit);
bool reserveAt(uintptr_t address, size_t size);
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
constexpr int kFailureCode = 3;
#else
constexpr bool kExpandsNewlines = false;
constexpr int kFailureCode = 134;
#endif

uintptr_t imageEnd();
void detachWhenThreadEnds();
void constructForeignObjects();
void prepareLibrary();
int64_t monotonicNanoseconds();
int64_t systemNanoseconds();

void* allocateNative(size_t size);
void* resizeNative(void* memory, size_t size);
void freeNative(void* memory);

constexpr ptrdiff_t kReadFailed = -1;
ptrdiff_t readInput(uint8_t* buffer, size_t capacity);
bool fillRandom(uint8_t* bytes, size_t count);

struct String;

String* programName();
String* processorLimit();
int processorCount();
uint64_t threadIdentifier();
int64_t peakResidentBytes();

}
