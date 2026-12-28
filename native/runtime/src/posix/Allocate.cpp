#include "Heap.h"

extern "C" sora::Object* sora_allocate(sora::TypeInfo* type, uint32_t elementCount) { return sora::heap.allocate(type, elementCount); }
