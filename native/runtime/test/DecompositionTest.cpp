#include "TestSupport.h"

extern "C" {

int32_t Kotlin_text_regex_getCanonicalClassInternal(int32_t codePoint);
bool Kotlin_text_regex_hasSingleCodepointDecompositionInternal(int32_t codePoint);
sora::Array* Kotlin_text_regex_getDecompositionInternal(int32_t codePoint);
int32_t Kotlin_text_regex_decomposeCodePoint(int32_t codePoint, sora::Array* output, int32_t start);
int32_t Kotlin_text_regex_decomposeString(sora::Array* input, int32_t length, sora::Array* output);

}

namespace sora::test {

void testDecompositions() {
    EXPECT(Kotlin_text_regex_getCanonicalClassInternal('a') == 0 && Kotlin_text_regex_getCanonicalClassInternal(0x301) == 230);
    EXPECT(Kotlin_text_regex_getCanonicalClassInternal(0) == 0 && Kotlin_text_regex_getCanonicalClassInternal(0x10FFFF) == 0);
    EXPECT(Kotlin_text_regex_hasSingleCodepointDecompositionInternal('K') && !Kotlin_text_regex_hasSingleCodepointDecompositionInternal('a'));
    EXPECT(!Kotlin_text_regex_getDecompositionInternal('a'));
    auto* decomposition = Kotlin_text_regex_getDecompositionInternal(0x1EA4);
    EXPECT(decomposition->count == 3 && decomposition->elements<int32_t>()[0] == 'A' && decomposition->elements<int32_t>()[1] == 0x302);
    EXPECT(decomposition->elements<int32_t>()[2] == 0x301);
    Handle<Array> output(Array::create(sora_int_array_type, 8));
    EXPECT(Kotlin_text_regex_decomposeCodePoint(0x2FA1D, output, 2) == 1 && output->elements<int32_t>()[2] == 0x2A600);
    Handle<Array> input(Array::create(sora_int_array_type, 2));
    input->elements<int32_t>()[0] = 'x';
    input->elements<int32_t>()[1] = 0x1D160;
    EXPECT(Kotlin_text_regex_decomposeString(input, 2, output) == 4 && output->elements<int32_t>()[0] == 'x');
    EXPECT(output->elements<int32_t>()[1] == 0x1D158 && output->elements<int32_t>()[2] == 0x1D165 && output->elements<int32_t>()[3] == 0x1D16E);
}

}
