#include <stdlib.h>

#include "Platform.h"

namespace sora {

void* allocateNative(size_t size) { return calloc(1, size); }

void* resizeNative(void* memory, size_t size) { return realloc(memory, size); }

void freeNative(void* memory) { free(memory); }

}
