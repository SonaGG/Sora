#pragma once

#include "ForeignKind.h"
#include "Object.h"
#include "ObjectiveApi.h"
#include "ReferenceTable.h"

namespace sora {

struct ForeignClass {
    Class cls;
    ForeignKind kind;
    ptrdiff_t slotOffset;
    Class superclass;
    TypeInfo* type;

    bool isManaged() const { return kind >= ForeignKind::kInstance; }
    ReferenceSlot*& slotOf(id object) const {
        return *reinterpret_cast<ReferenceSlot**>(reinterpret_cast<uint8_t*>(object) + slotOffset);
    }
};

}
