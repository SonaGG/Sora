#include "OutputBuffer.h"
#include "Thread.h"
#include "Utf8.h"

extern "C" {

sora::String* sora_double_to_string(double value);
sora::String* sora_float_to_string(float value);

}

namespace {

int32_t moveText(sora::String* text, uint8_t* target) {
    auto length = text->length();
    __builtin_memcpy(target, text->narrow(), length);
    auto* begin = reinterpret_cast<uint8_t*>(text);
    __builtin_memset(begin, 0, static_cast<size_t>(sora_thread.top - begin));
    sora_thread.top = begin;
    return static_cast<int32_t>(length);
}

}

extern "C" {

int32_t sora_format_double(double value, uint8_t* target) { return moveText(sora_double_to_string(value), target); }

int32_t sora_format_float(float value, uint8_t* target) { return moveText(sora_float_to_string(value), target); }

int32_t sora_encode_text(sora::String* text, uint8_t* target) {
    sora::writeUtf8(text, target);
    return static_cast<int32_t>(sora::encodedUtf8Size(text));
}

void sora_print_text(const uint8_t* text, int32_t size) {
    if constexpr (!sora::kExpandsNewlines) return sora::writeOutput(reinterpret_cast<const char*>(text), static_cast<size_t>(size));
    int32_t begin = 0;
    for (int32_t index = 0; index <= size; ++index) {
        if (index < size && text[index] != '\n') continue;
        sora::writeOutput(reinterpret_cast<const char*>(text + begin), static_cast<size_t>(index - begin));
        if (index < size) sora::writeOutput("\r\n", 2);
        begin = index + 1;
    }
}

}
