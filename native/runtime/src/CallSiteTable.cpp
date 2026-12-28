#include "CallSiteTable.h"

#include "Platform.h"

namespace sora {

namespace {

constexpr uint8_t kOmitted = 0xFF;
constexpr uint8_t kVariableLength = 0x01;
constexpr uint8_t kFourBytes = 0x03;

uintptr_t readVariable(const uint8_t*& cursor) {
    uintptr_t value = 0;
    unsigned shift = 0;
    uint8_t byte;
    do {
        byte = *cursor++;
        value |= static_cast<uintptr_t>(byte & 0x7F) << shift;
        shift += 7;
    } while (byte & 0x80);
    return value;
}

uintptr_t read(const uint8_t*& cursor, uint8_t encoding) {
    if (encoding == kVariableLength) return readVariable(cursor);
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
    if (*cursor++ != kOmitted) readVariable(cursor);
    uint8_t encoding = *cursor++;
    uintptr_t length = readVariable(cursor);
    auto* end = cursor + length;
    uintptr_t offset = returnAddress - 1 - function;
    while (cursor < end) {
        uintptr_t start = read(cursor, encoding);
        uintptr_t size = read(cursor, encoding);
        uintptr_t landingPad = read(cursor, encoding);
        readVariable(cursor);
        if (offset - start < size) return landingPad ? function + landingPad : 0;
    }
    return 0;
}

}
