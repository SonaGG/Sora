#include "ForeignReferences.h"
#include "Message.h"
#include "Outside.h"
#include "Receiver.h"
#include "Selectors.h"
#include "Utf8.h"

extern "C" {

bool sora_objc_equals(sora::Object* self, sora::Object* other) {
    if (self == other) return true;
    if (!other) return false;
    sora::Receiver receiver(self);
    auto right = sora::toForeign(other);
    BOOL isEqual = receiver.get() == right;
    sora::outside([&, left = receiver.get()] {
        if (!isEqual) isEqual = sora::send<BOOL>(left, sora::selectors.isEqual, right);
        objc_release(right);
    });
    return isEqual;
}

int32_t sora_objc_hash(sora::Object* self) {
    sora::Receiver receiver(self);
    uint64_t hash;
    sora::outside([&, foreign = receiver.get()] { hash = sora::send<uint64_t>(foreign, sora::selectors.hash); });
    return static_cast<int32_t>(hash);
}

sora::Object* sora_objc_description(sora::Object* self) {
    sora::Receiver receiver(self);
    id description;
    sora::outside([&, foreign = receiver.get()] {
        auto* pool = objc_autoreleasePoolPush();
        description = objc_retain(sora::send(foreign, sora::selectors.description));
        objc_autoreleasePoolPop(pool);
    });
    return description ? sora::takeForeign(description) : sora::decodeText("null");
}

}
