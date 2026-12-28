#pragma once

#include "FrameDescription.h"
#include "Registers.h"

namespace sora {

struct UnwindRow {
    enum Kind : uint8_t { kUnchanged, kSaved, kValue, kRegister, kSavedAt, kValueAt, kUndefined };

    struct Rule {
        Kind kind;
        intptr_t value;
    };

    uint64_t frameRegister;
    intptr_t frameOffset;
    const uint8_t* frameExpression;
    size_t argumentsSize;
    Rule rules[kRegisterCount];

    static UnwindRow at(const CommonDescription& common, const FrameDescription& description, uintptr_t address);
};

}
