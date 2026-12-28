#include "Array.h"
#include "String.h"

extern "C" {

bool Kotlin_String_equals(sora::String* string, sora::Object* other);

sora::Object* sora_find_enum_entry(sora::Array* entries, sora::String* name, uint32_t nameOffset) {
    auto* references = entries->elements<sora::CompressedReference>();
    for (uint32_t index = 0; index < entries->count; ++index) {
        auto* entry = sora::decompress<sora::Object>(references[index]);
        if (Kotlin_String_equals(name, sora::decompress<sora::String>(*entry->field(nameOffset)))) return entry;
    }
    return nullptr;
}

}
