#include "../src/ForeignStack.h"
#include "TestSupport.h"

namespace sora::test {

namespace {

template <typename T, size_t N>
bool equals(const T* actual, const T (&expected)[N]) {
    for (size_t index = 0; index < N; ++index) {
        if (actual[index] != expected[index]) return false;
    }
    return true;
}

bool isUtf8(const uint8_t* actual, const char* expected) {
    size_t index = 0;
    for (; expected[index]; ++index) {
        if (actual[index] != static_cast<uint8_t>(expected[index])) return false;
    }
    return !actual[index];
}

}

void testForeignStack() {
    auto* mark = sora_foreign_mark();
    EXPECT(isUtf8(sora_foreign_string(text(u"plain")), "plain"));
    EXPECT(isUtf8(sora_foreign_string(text(u"caf\u00E9")), "caf\xC3\xA9"));
    EXPECT(isUtf8(sora_foreign_string(text(u"\u4F60\U0001F389")), "\xE4\xBD\xA0\xF0\x9F\x8E\x89"));
    EXPECT(equals(sora_foreign_wide_string(text(u"wide")), u"wide"));
    EXPECT(equals(sora_foreign_wide_string(text(u"\u4F60!")), u"\u4F60!"));
    EXPECT(!sora_foreign_string(nullptr) && !sora_foreign_wide_string(nullptr));
    for (int64_t size : {1, 100, 20000, 100, 50000}) {
        auto* memory = sora_foreign_allocate(size);
        EXPECT(!(reinterpret_cast<uintptr_t>(memory) & 15));
        __builtin_memset(memory, 0xAA, static_cast<size_t>(size));
    }
    sora_foreign_release(mark);
    EXPECT(sora_foreign_mark() == mark);
}

}
