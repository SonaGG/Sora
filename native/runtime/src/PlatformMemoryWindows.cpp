#include <windows.h>

#include "Platform.h"

namespace sora {

void* allocateNative(size_t size) { return HeapAlloc(GetProcessHeap(), HEAP_ZERO_MEMORY, size); }

void* resizeNative(void* memory, size_t size) {
    return memory ? HeapReAlloc(GetProcessHeap(), 0, memory, size) : allocateNative(size);
}

void freeNative(void* memory) { HeapFree(GetProcessHeap(), 0, memory); }

}
