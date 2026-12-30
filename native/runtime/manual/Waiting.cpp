#include "Object.h"
#include "Threading.h"

namespace {

constexpr uint32_t kValueOffset = 8;

}

extern "C" {

void sora_wait(sora::Object* word, int32_t value) { sora::waitWhileEqual(word->field(kValueOffset), static_cast<uint32_t>(value), sora::kForever); }

void sora_wake(sora::Object* word) { sora::wakeOne(word->field(kValueOffset)); }

}
