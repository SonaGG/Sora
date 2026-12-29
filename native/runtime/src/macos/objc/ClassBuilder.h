#pragma once

#include "ForeignClass.h"
#include "ForeignMethod.h"

namespace sora {

class ClassBuilder {
public:
    ClassBuilder(Class superclass, const char* name);

    void add(const ForeignMethod& method);
    void add(const ForeignMethod* methods, size_t count);
    void add(objc_protocol* protocol);
    void addSlot();
    Class build(ForeignKind kind, TypeInfo* type);

private:
    Class superclass_;
    Class cls_;
};

}
