#include "Heap.h"

extern "C" sora::Object* sora_allocate_slow(sora::TypeInfo* type, uint32_t elementCount) { return sora::heap.allocate(type, elementCount); }
