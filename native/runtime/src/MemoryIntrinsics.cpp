#include <cstddef>
#include <cstdint>

extern "C" {

__attribute__((no_builtin("memcpy"))) void* memcpy(void* target, const void* source, size_t size) {
    auto* result = target;
    __asm__ volatile("rep movsb" : "+D"(target), "+S"(source), "+c"(size) : : "memory");
    return result;
}

__attribute__((no_builtin("memset"))) void* memset(void* target, int value, size_t size) {
    auto* result = target;
    __asm__ volatile("rep stosb" : "+D"(target), "+c"(size) : "a"(value) : "memory");
    return result;
}

int memcmp(const void* left, const void* right, size_t size) {
    auto* first = static_cast<const uint8_t*>(left);
    auto* second = static_cast<const uint8_t*>(right);
    for (; size >= 8; size -= 8, first += 8, second += 8) {
        uint64_t a;
        uint64_t b;
        __builtin_memcpy(&a, first, 8);
        __builtin_memcpy(&b, second, 8);
        if (a != b) return __builtin_bswap64(a) < __builtin_bswap64(b) ? -1 : 1;
    }
    for (; size; --size, ++first, ++second) {
        if (*first != *second) return *first < *second ? -1 : 1;
    }
    return 0;
}

}
