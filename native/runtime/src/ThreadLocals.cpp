#include "Array.h"
#include "RootScope.h"

extern "C" {

extern const uint32_t sora_thread_local_count;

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
