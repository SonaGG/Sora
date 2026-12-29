#pragma once

#include "Object.h"

namespace sora {

struct StaticObjects {
    uint32_t count;
    uint32_t addresses[];
};

}

extern "C" __attribute__((weak)) const sora::StaticObjects sora_static_objects;
extern "C" __attribute__((weak)) const sora::StaticObjects sora_static_references;

namespace sora {

template <typename Visit>
void visitStaticObjects(Visit visit) {
    if (!&sora_static_objects) return;
    for (uint32_t index = 0; index < sora_static_objects.count; ++index) {
        visit(inImage<Object>(sora_static_objects.addresses[index]));
    }
}

inline void compressStaticReferences() {
    if (!&sora_static_references) return;
    for (uint32_t index = 0; index < sora_static_references.count; ++index) {
        auto* reference = inImage<CompressedReference>(sora_static_references.addresses[index]);
        *reference = compress(inImage<Object>(*reference));
    }
}

}
