#include "ForeignStack.h"

#include "CodeUnits.h"
#include "Platform.h"
#include "Thread.h"
#include "Utf8.h"

namespace sora {

struct ForeignChunk {
    ForeignChunk* previous;
    uint8_t* end;

    uint8_t* begin() { return reinterpret_cast<uint8_t*>(this + 1); }
    bool contains(const uint8_t* address) { return address >= begin() && address <= end; }
};

namespace {

constexpr size_t kChunkSize = size_t{16} << 10;
constexpr size_t kAlignment = 16;

void addChunk(size_t size) {
    size_t capacity = size > kChunkSize ? size : kChunkSize;
    auto* chunk = static_cast<ForeignChunk*>(allocateNative(sizeof(ForeignChunk) + capacity));
    if (!chunk) fail("out of memory");
    chunk->previous = sora_thread.foreignChunk;
    chunk->end = chunk->begin() + capacity;
    sora_thread.foreignChunk = chunk;
    sora_thread.foreignTop = chunk->begin();
}

uint8_t* allocate(size_t size) {
    size = (size + kAlignment - 1) & ~(kAlignment - 1);
    auto* chunk = sora_thread.foreignChunk;
    if (!chunk || size > static_cast<size_t>(chunk->end - sora_thread.foreignTop)) addChunk(size);
    auto* result = sora_thread.foreignTop;
    sora_thread.foreignTop += size;
    return result;
}

}

}

extern "C" {

uint8_t* sora_foreign_mark() {
    if (!sora_thread.foreignChunk) sora::addChunk(0);
    return sora_thread.foreignTop;
}

void sora_foreign_release(uint8_t* mark) {
    while (!sora_thread.foreignChunk->contains(mark)) {
        auto* chunk = sora_thread.foreignChunk;
        sora_thread.foreignChunk = chunk->previous;
        sora::freeNative(chunk);
    }
    sora_thread.foreignTop = mark;
}

uint8_t* sora_foreign_allocate(int64_t size) { return sora::allocate(static_cast<size_t>(size)); }

uint8_t* sora_foreign_string(sora::Object* object) {
    if (!object) return nullptr;
    auto* string = static_cast<sora::String*>(object);
    auto size = sora::encodedUtf8Size(string);
    auto* result = sora::allocate(size + 1);
    sora::writeUtf8(string, result);
    result[size] = 0;
    return result;
}

char16_t* sora_foreign_wide_string(sora::Object* object) {
    if (!object) return nullptr;
    auto* string = static_cast<sora::String*>(object);
    auto length = string->length();
    auto* result = reinterpret_cast<char16_t*>(sora::allocate((length + 1) * sizeof(char16_t)));
    if (string->isWide) __builtin_memcpy(result, string->wide(), length * sizeof(char16_t));
    else sora::widen(string->narrow(), result, length);
    result[length] = 0;
    return result;
}

}
