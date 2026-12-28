#pragma once

#include "String.h"

namespace sora {

String* decodeUtf8(Object* owner, const uint8_t* bytes, size_t count, bool isStrict);

}
