#include "Foundation.h"

#include "AutoreleasePools.h"
#include "ForeignClassTable.h"
#include "ForeignWeakReferences.h"
#include "Heap.h"
#include "JobPool.h"
#include "Message.h"
#include "Selectors.h"

namespace sora {

Foundation foundation;
Selectors selectors;
ForeignClassTable foreignClasses;

void Foundation::load() {
    object = objc_getClass("NSObject");
    string = objc_getClass("NSString");
    number = objc_getClass("NSNumber");
    array = objc_getClass("NSArray");
    mutableArray = objc_getClass("NSMutableArray");
    set = objc_getClass("NSSet");
    mutableSet = objc_getClass("NSMutableSet");
    dictionary = objc_getClass("NSDictionary");
    mutableDictionary = objc_getClass("NSMutableDictionary");
    enumerator = objc_getClass("NSEnumerator");
    exception = objc_getClass("NSException");
    null = send(asObject(objc_getClass("NSNull")), sel_registerName("null"));
}

namespace {

void recognise(Class cls, ForeignKind kind) {
    if (cls) foreignClasses.add({cls, kind, 0, nullptr, nullptr});
}

void recogniseFoundation() {
    recognise(foundation.object, ForeignKind::kObject);
    recognise(foundation.string, ForeignKind::kString);
    recognise(foundation.number, ForeignKind::kNumber);
    recognise(objc_getClass("NSDecimalNumber"), ForeignKind::kObject);
    recognise(object_getClass(send(asObject(foundation.number), sel_registerName("numberWithBool:"), BOOL{1})), ForeignKind::kBoolean);
    recognise(foundation.array, ForeignKind::kList);
    recognise(foundation.mutableArray, ForeignKind::kMutableList);
    recognise(foundation.set, ForeignKind::kSet);
    recognise(foundation.dictionary, ForeignKind::kMap);
}

[[gnu::constructor]] void prepare() {
    if (pthread_main_np()) objc_autoreleasePoolPush();
    selectors.load();
    foundation.load();
    recogniseFoundation();
    JobPool::use(enterPool, leavePool);
    heap.weakReferences().createForeignWith(createForeignWeakReference);
}

}

}
