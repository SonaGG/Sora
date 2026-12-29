#include "Exceptions.h"
#include "KotlinInstance.h"
#include "ObjectiveClass.h"

extern "C" sora::Object* sora_objc_instantiate(sora::ObjectiveClass* definition) {
    auto* object = sora::instantiate(__atomic_load_n(&definition->cls, __ATOMIC_ACQUIRE));
    if (!object) sora_throw_out_of_memory_error();
    return object;
}
