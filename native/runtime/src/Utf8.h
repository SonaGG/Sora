#pragma once

#include "String.h"

namespace sora {

size_t encodedUtf8Size(String* string);
void writeUtf8(String* string, uint8_t* target);
String* decodeUtf8(Object* owner, const uint8_t* bytes, size_t count, bool isStrict);
String* decodeText(const char* text);

}
