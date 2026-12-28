#include "PointerEncoding.h"

#include "Platform.h"

namespace sora {

uintptr_t PointerEncoding::readValue(ByteReader& reader) const {
    switch (code_ & 0x0F) {
        case 0x00:
        case 0x04:
        case 0x0C: return reader.take<uint64_t>();
        case 0x01: return reader.next();
        case 0x02: return reader.take<uint16_t>();
        case 0x03: return reader.take<uint32_t>();
        case 0x09: return static_cast<uintptr_t>(reader.nextSigned());
        case 0x0A: return static_cast<uintptr_t>(intptr_t{reader.take<int16_t>()});
        case 0x0B: return static_cast<uintptr_t>(intptr_t{reader.take<int32_t>()});
        default: fail("unknown pointer encoding in unwind data");
    }
}

}
