#include "ForeignNumbers.h"

#include "Foundation.h"
#include "KotlinTypes.h"
#include "Message.h"
#include "Selectors.h"
#include "String.h"

namespace sora {

namespace {

template <typename T>
T& valueOf(Object* box) {
    return *reinterpret_cast<T*>(box + 1);
}

template <typename T>
Object* box(TypeInfo& type, T value) {
    auto* result = sora_allocate(&type, 0);
    valueOf<T>(result) = value;
    return result;
}

template <typename T>
Object* boxInteger(TypeInfo& type, id number) {
    return box(type, static_cast<T>(send<int64_t>(number, selectors.longLongValue)));
}

template <typename Stored, typename Passed = Stored>
id create(Object* box, SEL initializer) {
    auto value = static_cast<Passed>(valueOf<Stored>(box));
    return send(objc_alloc(foundation.number), initializer, value);
}

}

Object* readBoolean(id number) { return box(sora_boolean_type, send<int8_t>(number, selectors.charValue) != 0); }

Object* readNumber(id number) {
    switch (*send<const char*>(number, selectors.objCType)) {
        case 'B': return readBoolean(number);
        case 'c': return boxInteger<int8_t>(sora_byte_type, number);
        case 's': return boxInteger<int16_t>(sora_short_type, number);
        case 'i': return boxInteger<int32_t>(sora_int_type, number);
        case 'C': return boxInteger<uint8_t>(sora_ubyte_type, number);
        case 'S': return boxInteger<uint16_t>(sora_ushort_type, number);
        case 'I': return boxInteger<uint32_t>(sora_uint_type, number);
        case 'L':
        case 'Q': return box(sora_ulong_type, send<uint64_t>(number, selectors.unsignedLongLongValue));
        case 'f': return box(sora_float_type, send<float>(number, selectors.floatValue));
        case 'd': return box(sora_double_type, send<double>(number, selectors.doubleValue));
        default: return boxInteger<int64_t>(sora_long_type, number);
    }
}

id toForeignNumber(Object* box, KotlinKind kind) {
    switch (kind) {
        case KotlinKind::kBoolean: return create<bool, BOOL>(box, selectors.initWithBool);
        case KotlinKind::kChar: return create<char16_t, uint16_t>(box, selectors.initWithUnsignedShort);
        case KotlinKind::kByte: return create<int8_t>(box, selectors.initWithChar);
        case KotlinKind::kShort: return create<int16_t>(box, selectors.initWithShort);
        case KotlinKind::kInt: return create<int32_t>(box, selectors.initWithInt);
        case KotlinKind::kLong: return create<int64_t>(box, selectors.initWithLongLong);
        case KotlinKind::kFloat: return create<float>(box, selectors.initWithFloat);
        case KotlinKind::kDouble: return create<double>(box, selectors.initWithDouble);
        case KotlinKind::kUByte: return create<uint8_t>(box, selectors.initWithUnsignedChar);
        case KotlinKind::kUShort: return create<uint16_t>(box, selectors.initWithUnsignedShort);
        case KotlinKind::kUInt: return create<uint32_t>(box, selectors.initWithUnsignedInt);
        default: return create<uint64_t>(box, selectors.initWithUnsignedLongLong);
    }
}

}
