#include <cstddef>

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

}
