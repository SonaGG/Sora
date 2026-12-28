#include "Array.h"
#include "RootScope.h"

extern "C" {

extern const uint32_t sora_thread_local_count;

bool sora_has_thread_local(uint32_t index) {
    auto* locals = static_cast<sora::Array*>(sora_thread.locals);
    return locals && locals->elements<sora::CompressedReference>()[index];
}

void sora_set_thread_local(uint32_t index, sora::Object* instance) {
    auto& thread = sora_thread;
    if (!thread.locals) {
        sora::RootScope scope(&instance, 1);
        auto* locals = sora::Array::create(sora_array_type, sora_thread_local_count);
        thread.locals = locals;
    }
    static_cast<sora::Array*>(thread.locals)->store(index, instance);
}

}
