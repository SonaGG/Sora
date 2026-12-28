#include "Expression.h"

namespace sora {

namespace {

enum Operation : uint8_t {
    kLoad = 0x06,
    kConstant = 0x08,
    kSignedConstant = 0x09,
    kAnd = 0x1A,
    kMinus = 0x1C,
    kPlus = 0x22,
    kPlusConstant = 0x23,
    kShiftLeft = 0x24,
    kAtLeast = 0x2A,
    kFirstLiteral = 0x30,
    kLastLiteral = 0x4F,
};

}

void ExpressionStack::apply(uint8_t operation, ByteReader& reader) {
    if (operation >= kFirstLiteral && operation <= kLastLiteral) return push(operation - kFirstLiteral);
    if (operation == kConstant) return push(reader.take<uint8_t>());
    if (operation == kSignedConstant) return push(static_cast<uintptr_t>(intptr_t{reader.take<int8_t>()}));
    auto right = pop();
    if (operation == kLoad) return push(*reinterpret_cast<const uintptr_t*>(right));
    if (operation == kPlusConstant) return push(right + reader.next());
    auto left = pop();
    switch (operation) {
        case kAnd: return push(left & right);
        case kMinus: return push(left - right);
        case kPlus: return push(left + right);
        case kShiftLeft: return push(left << right);
        case kAtLeast: return push(static_cast<intptr_t>(left) >= static_cast<intptr_t>(right));
        default: fail("unknown operation in an unwind expression");
    }
}

}
