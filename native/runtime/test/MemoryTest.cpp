#include "TestSupport.h"

namespace sora::test {

namespace {

constexpr size_t kGuard = 40;
constexpr size_t kSpace = 9000;

uint8_t actual[kSpace];
uint8_t expected[kSpace];

void prepare() {
    for (size_t index = 0; index < kSpace; ++index) {
        auto value = static_cast<uint8_t>(index * 167 + (index >> 8));
        *static_cast<volatile uint8_t*>(&actual[index]) = value;
        *static_cast<volatile uint8_t*>(&expected[index]) = value;
    }
}

bool isSame() {
    for (size_t index = 0; index < kSpace; ++index) {
        if (actual[index] != *static_cast<volatile uint8_t*>(&expected[index])) return false;
    }
    return true;
}

void checkMove(size_t source, size_t target, size_t size) {
    prepare();
    uint8_t copy[4200];
    for (size_t index = 0; index < size; ++index) copy[index] = *static_cast<volatile uint8_t*>(&expected[source + index]);
    for (size_t index = 0; index < size; ++index) *static_cast<volatile uint8_t*>(&expected[target + index]) = copy[index];
    EXPECT(__builtin_memmove(actual + target, actual + source, size) == actual + target);
    EXPECT(isSame());
}

void checkFill(size_t target, size_t size) {
    prepare();
    for (size_t index = 0; index < size; ++index) *static_cast<volatile uint8_t*>(&expected[target + index]) = 0xA5;
    EXPECT(__builtin_memset(actual + target, 0xA5, size) == actual + target);
    EXPECT(isSame());
}

int sign(int value) { return (value > 0) - (value < 0); }

void checkCompare(size_t size) {
    for (size_t index = 0; index < size; ++index) actual[index] = expected[index] = 0x80;
    EXPECT(__builtin_memcmp(actual, expected, size) == 0);
    for (size_t index = 0; index < size; ++index) {
        actual[index] = 0x7F;
        EXPECT(sign(__builtin_memcmp(actual, expected, size)) == -1);
        EXPECT(sign(__builtin_memcmp(expected, actual, size)) == 1);
        actual[index] = 0x80;
    }
}

}

void testMemory() {
    for (size_t size = 0; size <= 100; ++size) {
        checkMove(kGuard, 5000, size);
        checkFill(kGuard + size % 7, size);
        checkCompare(size);
        for (size_t distance : {0, 1, 3, 8, 15, 16, 17, 31, 32, 33, 64}) {
            checkMove(kGuard, kGuard + distance, size);
            checkMove(kGuard + distance, kGuard, size);
        }
    }
    for (size_t size : {2047, 2048, 2049, 4100}) {
        checkMove(kGuard + 1, 4800, size);
        checkMove(4800, kGuard + 1, size);
        checkMove(kGuard, kGuard + 1, size);
        checkMove(kGuard + 1, kGuard, size);
        checkMove(kGuard + 900, kGuard, size);
        checkMove(kGuard, kGuard + 900, size);
        checkFill(kGuard + 3, size);
    }
}

}
