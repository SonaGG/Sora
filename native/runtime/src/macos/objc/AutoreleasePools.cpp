#include "AutoreleasePools.h"

#include "ObjectiveApi.h"
#include "Outside.h"

namespace sora {

void* enterPool() { return objc_autoreleasePoolPush(); }

void leavePool(void* pool) {
    outside([pool] { objc_autoreleasePoolPop(pool); });
}

}

extern "C" {

void* Kotlin_objc_autoreleasePoolPush() { return sora::enterPool(); }

void Kotlin_objc_autoreleasePoolPop(void* pool) { sora::leavePool(pool); }

}
