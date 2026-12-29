#pragma once

#include "Foundation.h"
#include "ForeignClass.h"
#include "ForeignMethod.h"

namespace sora {

class WrapperClass {
public:
    template <size_t N>
    constexpr WrapperClass(const char* name, Class Foundation::*superclass, const ForeignMethod (&methods)[N], const char* protocol = nullptr)
        : name_(name), superclass_(superclass), methods_(methods), methodCount_(N), protocol_(protocol), entry_(nullptr) {}

    id wrap(Object* object);

private:
    const ForeignClass* prepare();

    const char* name_;
    Class Foundation::*superclass_;
    const ForeignMethod* methods_;
    size_t methodCount_;
    const char* protocol_;
    const ForeignClass* entry_;
};

extern WrapperClass wrappedObjects;
extern WrapperClass wrappedLists;
extern WrapperClass wrappedMutableLists;
extern WrapperClass wrappedSets;
extern WrapperClass wrappedMutableSets;
extern WrapperClass wrappedMaps;
extern WrapperClass wrappedMutableMaps;
extern WrapperClass wrappedIterators;

Object* wrappedTarget(id wrapper);

}
