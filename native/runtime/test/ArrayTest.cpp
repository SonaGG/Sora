#include "TestSupport.h"

extern "C" {

void Kotlin_Array_copyImpl(sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count);
void Kotlin_ByteArray_copyImpl(sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count);
void Kotlin_CharArray_copyImpl(sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count);
void Kotlin_LongArray_copyImpl(sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count);
void Kotlin_Array_fillImpl(sora::Array* array, int32_t from, int32_t to, sora::Object* value);
void Kotlin_BooleanArray_fillImpl(sora::Array* array, int32_t from, int32_t to, bool value);
void Kotlin_ByteArray_fillImpl(sora::Array* array, int32_t from, int32_t to, int8_t value);
void Kotlin_ShortArray_fillImpl(sora::Array* array, int32_t from, int32_t to, int16_t value);
void Kotlin_IntArray_fillImpl(sora::Array* array, int32_t from, int32_t to, int32_t value);
void Kotlin_LongArray_fillImpl(sora::Array* array, int32_t from, int32_t to, int64_t value);
void Kotlin_FloatArray_fillImpl(sora::Array* array, int32_t from, int32_t to, float value);
void Kotlin_DoubleArray_fillImpl(sora::Array* array, int32_t from, int32_t to, double value);
char16_t Kotlin_ByteArray_getCharAt(sora::Array* array, int32_t index);
int64_t Kotlin_ByteArray_getLongAt(sora::Array* array, int32_t index);
double Kotlin_ByteArray_getDoubleAt(sora::Array* array, int32_t index);
void Kotlin_ByteArray_setIntAt(sora::Array* array, int32_t index, int32_t value);
void Kotlin_ByteArray_setDoubleAt(sora::Array* array, int32_t index, double value);
sora::Array* Kotlin_emptyArray();

}

namespace sora::test {

namespace {

template <typename T, typename Fill>
void checkFill(TypeInfo& type, T value, Fill fill) {
    for (int32_t size = 0; size < 40; ++size) {
        for (int32_t from = 0; from <= size; from += 1 + size / 7) {
            auto* array = Array::create(type, static_cast<uint32_t>(size + 1));
            fill(array, from, size, value);
            bool isCorrect = array->elements<T>()[size] == T{};
            for (int32_t index = 0; index < size; ++index) isCorrect &= array->elements<T>()[index] == (index < from ? T{} : value);
            EXPECT(isCorrect);
        }
    }
    auto* array = Array::create(type, 4);
    EXPECT(catching([&] { fill(array, -1, 2, value); }) == Thrown::kIndexOutOfBounds);
    EXPECT(catching([&] { fill(array, 0, 5, value); }) == Thrown::kIndexOutOfBounds);
    EXPECT(catching([&] { fill(array, 3, 2, value); }) == Thrown::kIllegalArgument);
    EXPECT(catching([&] { fill(array, 0, INT32_MIN, value); }) == Thrown::kIllegalArgument);
}

void testCopy() {
    auto* numbers = arrayOf<int64_t>(sora_long_array_type, {1, 2, 3, 4, 5});
    Kotlin_LongArray_copyImpl(numbers, 0, numbers, 1, 4);
    EXPECT(contains<int64_t>(numbers, {1, 1, 2, 3, 4}));
    Kotlin_LongArray_copyImpl(numbers, 2, numbers, 0, 3);
    EXPECT(contains<int64_t>(numbers, {2, 3, 4, 3, 4}));
    auto* units = arrayOf<char16_t>(sora_char_array_type, {u'a', u'b', u'c'});
    Kotlin_CharArray_copyImpl(units, 1, units, 0, 2);
    EXPECT(contains<char16_t>(units, {u'b', u'c', u'c'}));
    Kotlin_CharArray_copyImpl(units, 3, units, 3, 0);
    for (auto action : {+[](Array* a) { Kotlin_ByteArray_copyImpl(a, 1, a, 0, INT32_MAX); }, +[](Array* a) { Kotlin_ByteArray_copyImpl(a, 0, a, INT32_MAX, 1); },
                        +[](Array* a) { Kotlin_ByteArray_copyImpl(a, INT32_MAX, a, 0, INT32_MAX); }, +[](Array* a) { Kotlin_ByteArray_copyImpl(a, 0, a, 0, -1); },
                        +[](Array* a) { Kotlin_ByteArray_copyImpl(a, -1, a, 0, 1); }, +[](Array* a) { Kotlin_ByteArray_copyImpl(a, 0, a, -1, 1); },
                        +[](Array* a) { Kotlin_ByteArray_copyImpl(a, 4, a, 0, 0); }, +[](Array* a) { Kotlin_ByteArray_copyImpl(a, 0, a, 2, 2); }}) {
        EXPECT(catching([&] { action(units); }) == Thrown::kArrayIndexOutOfBounds);
    }
}

void testReferences() {
    Handle<Array> source(Array::create(sora_array_type, 40000));
    Handle<Array> target(Array::create(sora_array_type, 40000));
    for (int round = 0; round < 6; ++round) {
        auto* filler = text(u"value");
        Kotlin_Array_fillImpl(source, 3, 7, filler);
        Kotlin_Array_copyImpl(source, 2, target, 39996, 4);
        text(u"garbage");
        text(u"garbage");
        for (int index = 39997; index < 40000; ++index) {
            auto* value = decompress<String>(target->elements<CompressedReference>()[index]);
            EXPECT(value && matches(value, u"value"));
        }
        EXPECT(target->elements<CompressedReference>()[39996] == 0);
        EXPECT(source->elements<CompressedReference>()[7] == 0);
    }
    Kotlin_Array_fillImpl(source, 0, 40000, nullptr);
    EXPECT(source->elements<CompressedReference>()[5] == 0);
    EXPECT(Kotlin_emptyArray()->count == 0);
}

void testByteAccess() {
    auto* bytes = arrayOf<uint8_t>(sora_byte_array_type, {1, 2, 3, 4, 5, 6, 7, 8, 9, 10});
    EXPECT(Kotlin_ByteArray_getCharAt(bytes, 8) == 0x0A09);
    EXPECT(Kotlin_ByteArray_getLongAt(bytes, 1) == 0x0908070605040302);
    Kotlin_ByteArray_setIntAt(bytes, 6, -2);
    EXPECT(contains<uint8_t>(bytes, {1, 2, 3, 4, 5, 6, 0xFE, 0xFF, 0xFF, 0xFF}));
    Kotlin_ByteArray_setDoubleAt(bytes, 1, -1.5);
    EXPECT(Kotlin_ByteArray_getDoubleAt(bytes, 1) == -1.5);
    EXPECT(catching([&] { Kotlin_ByteArray_getCharAt(bytes, 9); }) == Thrown::kArrayIndexOutOfBounds);
    EXPECT(catching([&] { Kotlin_ByteArray_getLongAt(bytes, 3); }) == Thrown::kArrayIndexOutOfBounds);
    EXPECT(catching([&] { Kotlin_ByteArray_getLongAt(bytes, -1); }) == Thrown::kArrayIndexOutOfBounds);
    EXPECT(catching([&] { Kotlin_ByteArray_setIntAt(bytes, INT32_MAX, 0); }) == Thrown::kArrayIndexOutOfBounds);
    auto* small = Array::create(sora_byte_array_type, 1);
    EXPECT(catching([&] { Kotlin_ByteArray_getLongAt(small, 0); }) == Thrown::kArrayIndexOutOfBounds);
}

}

void testArrays() {
    checkFill<bool>(sora_boolean_array_type, true, Kotlin_BooleanArray_fillImpl);
    checkFill<int8_t>(sora_byte_array_type, -3, Kotlin_ByteArray_fillImpl);
    checkFill<int16_t>(sora_short_array_type, -300, Kotlin_ShortArray_fillImpl);
    checkFill<int32_t>(sora_int_array_type, 0x12345678, Kotlin_IntArray_fillImpl);
    checkFill<int64_t>(sora_long_array_type, 0x123456789ABCDEF0, Kotlin_LongArray_fillImpl);
    checkFill<float>(sora_float_array_type, 1.5f, Kotlin_FloatArray_fillImpl);
    checkFill<double>(sora_double_array_type, -2.25, Kotlin_DoubleArray_fillImpl);
    testCopy();
    testReferences();
    testByteAccess();
}

}
