#include "Array.h"
#include "Exceptions.h"
#include "Platform.h"

extern "C" void Kotlin_Uuid_getRandomBytes(sora::Array* array, int32_t count) {
    if (!sora::fillRandom(array->elements<uint8_t>(), static_cast<size_t>(count))) sora_throw_illegal_state_exception();
}
