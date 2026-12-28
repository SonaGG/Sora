#include "CodeUnits.h"

extern "C" {

bool Kotlin_Char_isHighSurrogate(char16_t unit) { return sora::isHighSurrogate(unit); }

bool Kotlin_Char_isLowSurrogate(char16_t unit) { return sora::isLowSurrogate(unit); }

bool Kotlin_Char_isISOControl(char16_t unit) { return (unit & ~0x80u) < 0x20 || unit == 0x7F; }

}
