#include "CallSiteTable.h"

#include "ByteReader.h"
#include "Platform.h"

namespace sora {

namespace {

constexpr uint8_t kOmitted = 0xFF;
constexpr uint8_t kVariableLength = 0x01;
constexpr uint8_t kFourBytes = 0x03;

uintptr_t read(ByteReader& reader, uint8_t encoding) {
    if (encoding == kVariableLength) return reader.next();
    if (encoding != kFourBytes) fail("unknown call site encoding");
    return reader.take<uint32_t>();
}

}

uintptr_t findLandingPad(const uint8_t* table, uintptr_t function, uintptr_t returnAddress) {
    ByteReader reader(table);
    if (reader.take<uint8_t>() != kOmitted) fail("unknown landing pad base");
    if (reader.take<uint8_t>() != kOmitted) reader.next();
    auto encoding = reader.take<uint8_t>();
    uintptr_t length = reader.next();
    auto* end = reader.cursor() + length;
    uintptr_t offset = returnAddress - 1 - function;
    while (reader.cursor() < end) {
        uintptr_t start = read(reader, encoding);
        uintptr_t size = read(reader, encoding);
        uintptr_t landingPad = read(reader, encoding);
        reader.next();
        if (offset - start < size) return landingPad ? function + landingPad : 0;
    }
    return 0;
}

}
