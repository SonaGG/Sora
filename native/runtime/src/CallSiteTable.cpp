#include "CallSiteTable.h"

#include "Platform.h"
#include "VariableLength.h"

namespace sora {

namespace {

constexpr uint8_t kOmitted = 0xFF;
constexpr uint8_t kVariableLength = 0x01;
constexpr uint8_t kFourBytes = 0x03;

uintptr_t read(const uint8_t*& cursor, uint8_t encoding) {
    if (encoding == kVariableLength) return readUnsigned(cursor);
    if (encoding != kFourBytes) fail("unknown call site encoding");
    uint32_t value;
    __builtin_memcpy(&value, cursor, sizeof(value));
    cursor += sizeof(value);
    return value;
}

}

uintptr_t findLandingPad(const uint8_t* table, uintptr_t function, uintptr_t returnAddress) {
    auto* cursor = table;
    if (*cursor++ != kOmitted) fail("unknown landing pad base");
    if (*cursor++ != kOmitted) readUnsigned(cursor);
    uint8_t encoding = *cursor++;
    uintptr_t length = readUnsigned(cursor);
    auto* end = cursor + length;
    uintptr_t offset = returnAddress - 1 - function;
    while (cursor < end) {
        uintptr_t start = read(cursor, encoding);
        uintptr_t size = read(cursor, encoding);
        uintptr_t landingPad = read(cursor, encoding);
        readUnsigned(cursor);
        if (offset - start < size) return landingPad ? function + landingPad : 0;
    }
    return 0;
}

}
