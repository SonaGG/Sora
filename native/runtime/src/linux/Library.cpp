#include "ImageCopy.h"

extern "C" {

extern const ElfW(Ehdr) __ehdr_start;

}

namespace sora {

namespace {

uintptr_t copy;

uintptr_t placeOnce() {
    if (!copy) copy = ImageCopy(__ehdr_start).place();
    return copy;
}

}

}

extern "C" {

void sora_load() { sora::placeOnce(); }

void* sora_publish(void* function) {
    return reinterpret_cast<void*>(reinterpret_cast<uintptr_t>(function) - reinterpret_cast<uintptr_t>(&__ehdr_start) + sora::placeOnce());
}

}
