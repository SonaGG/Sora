#include "KotlinKind.h"

#include "KotlinTypes.h"
#include "String.h"

extern "C" bool Kotlin_TypeInfo_isInstance(sora::Object* object, sora::TypeInfo* type);

namespace sora {

namespace {

struct Candidate {
    TypeInfo* type;
    KotlinKind kind;
};

constexpr size_t kCacheSize = 64;
constexpr unsigned kTypeShift = 32;

uint64_t cache[kCacheSize];

KotlinKind classify(Object* object) {
    const Candidate exact[] = {
        {&sora_string_type, KotlinKind::kString}, {&sora_boolean_type, KotlinKind::kBoolean}, {&sora_char_type, KotlinKind::kChar},
        {&sora_byte_type, KotlinKind::kByte},     {&sora_short_type, KotlinKind::kShort},     {&sora_int_type, KotlinKind::kInt},
        {&sora_long_type, KotlinKind::kLong},     {&sora_float_type, KotlinKind::kFloat},     {&sora_double_type, KotlinKind::kDouble},
        {&sora_ubyte_type, KotlinKind::kUByte},   {&sora_ushort_type, KotlinKind::kUShort},   {&sora_uint_type, KotlinKind::kUInt},
        {&sora_ulong_type, KotlinKind::kULong},
    };
    const Candidate interfaces[] = {
        {&sora_mutable_list_type, KotlinKind::kMutableList}, {&sora_list_type, KotlinKind::kList},
        {&sora_mutable_set_type, KotlinKind::kMutableSet},   {&sora_set_type, KotlinKind::kSet},
        {&sora_mutable_map_type, KotlinKind::kMutableMap},   {&sora_map_type, KotlinKind::kMap},
    };
    for (auto& candidate : exact) {
        if (object->typeInfo() == candidate.type) return candidate.kind;
    }
    for (auto& candidate : interfaces) {
        if (candidate.type && Kotlin_TypeInfo_isInstance(object, candidate.type)) return candidate.kind;
    }
    return KotlinKind::kObject;
}

}

KotlinKind kindOf(Object* object) {
    auto& entry = cache[(object->type >> 3 ^ object->type >> 9) % kCacheSize];
    auto cached = __atomic_load_n(&entry, __ATOMIC_RELAXED);
    if (cached >> kTypeShift == object->type) return static_cast<KotlinKind>(static_cast<uint32_t>(cached));
    auto kind = classify(object);
    __atomic_store_n(&entry, uint64_t{object->type} << kTypeShift | static_cast<uint32_t>(kind), __ATOMIC_RELAXED);
    return kind;
}

}
