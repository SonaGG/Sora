#pragma once

#include "ByteReader.h"
#include "Platform.h"

namespace sora {

class ExpressionStack {
public:
    void push(uintptr_t value) {
        if (count_ == kCapacity) fail("an unwind expression is too deep");
        values_[count_++] = value;
    }

    uintptr_t pop() {
        if (!count_) fail("an unwind expression is malformed");
        return values_[--count_];
    }

    void apply(uint8_t operation, ByteReader& reader);

private:
    static constexpr size_t kCapacity = 8;

    uintptr_t values_[kCapacity];
    size_t count_ = 0;
};

template <typename Registers>
uintptr_t evaluate(const uint8_t* expression, Registers registers, uintptr_t initial = 0) {
    constexpr uint8_t kFirstRegister = 0x70;
    constexpr uint8_t kLastRegister = 0x8F;
    ExpressionStack stack;
    stack.push(initial);
    ByteReader reader(expression);
    size_t length = reader.next();
    auto* end = reader.cursor() + length;
    while (reader.cursor() < end) {
        auto operation = reader.take<uint8_t>();
        if (operation >= kFirstRegister && operation <= kLastRegister) {
            stack.push(registers(operation - kFirstRegister) + static_cast<uintptr_t>(reader.nextSigned()));
        } else {
            stack.apply(operation, reader);
        }
    }
    return stack.pop();
}

}
