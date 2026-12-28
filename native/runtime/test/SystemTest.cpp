#include "TestSupport.h"

extern "C" {

void* Kotlin_interop_malloc(int64_t size, int32_t alignment);
void Kotlin_interop_free(void* memory);
int64_t Kotlin_system_getSteadyTimeNanos();
int64_t Kotlin_system_getSystemTimeNanos();
int32_t Konan_Platform_getAvailableProcessors();
sora::String* Konan_Platform_getProgramName();
sora::String* Konan_Platform_getAvailableProcessorsEnv();
void Kotlin_Uuid_getRandomBytes(sora::Array* array, int32_t count);
sora::String* Kotlin_io_Console_readlnOrNull();

}

namespace sora::test {

void testSystem() {
    for (int32_t alignment = 1; alignment <= 4096; alignment *= 2) {
        auto* memory = static_cast<uint8_t*>(Kotlin_interop_malloc(100, alignment));
        EXPECT(memory && !(reinterpret_cast<uintptr_t>(memory) & static_cast<uintptr_t>(alignment - 1)));
        uint8_t seen = 0;
        for (int index = 0; index < 100; ++index) seen |= memory[index];
        EXPECT(!seen);
        __builtin_memset(memory, 0xFF, 100);
        Kotlin_interop_free(memory);
    }
    EXPECT(!Kotlin_interop_malloc(-1, 8) && !Kotlin_interop_malloc(INT64_MAX, 8));
    Kotlin_interop_free(nullptr);
    auto start = Kotlin_system_getSteadyTimeNanos();
    EXPECT(Kotlin_system_getSteadyTimeNanos() >= start);
    EXPECT(Kotlin_system_getSystemTimeNanos() > 1700000000000000000);
    EXPECT(Konan_Platform_getAvailableProcessors() > 0);
    EXPECT(Konan_Platform_getProgramName()->length() > 0);
    EXPECT(!Konan_Platform_getAvailableProcessorsEnv());
    auto* bytes = Array::create(sora_byte_array_type, 64);
    Kotlin_Uuid_getRandomBytes(bytes, 64);
    int zeros = 0;
    for (int index = 0; index < 64; ++index) zeros += !bytes->elements<uint8_t>()[index];
    EXPECT(zeros < 16);
    static bool hasRead;
    if (hasRead) return;
    hasRead = true;
    EXPECT(matches(Kotlin_io_Console_readlnOrNull(), u"first"));
    EXPECT(matches(Kotlin_io_Console_readlnOrNull(), u""));
    EXPECT(matches(Kotlin_io_Console_readlnOrNull(), u"caf\u00E9 \u4F60"));
    EXPECT(Kotlin_io_Console_readlnOrNull()->length() == 20000);
    EXPECT(matches(Kotlin_io_Console_readlnOrNull(), u"last"));
    EXPECT(!Kotlin_io_Console_readlnOrNull());
    EXPECT(!Kotlin_io_Console_readlnOrNull());
}

}
