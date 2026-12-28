#include "UnwindSection.h"

#include "PointerEncoding.h"

namespace sora {

namespace {

struct Entry {
    int32_t function;
    int32_t description;
};

}

const uint8_t* UnwindSection::find(uintptr_t address) const {
    if (!index) return nullptr;
    ByteReader reader(index);
    reader.skip(1);
    PointerEncoding sectionEncoding(reader.take<uint8_t>());
    PointerEncoding countEncoding(reader.take<uint8_t>());
    if (reader.take<uint8_t>() != PointerEncoding::kFourSignedBytesFromTable) return nullptr;
    sectionEncoding.read(reader);
    size_t count = countEncoding.read(reader);
    auto* entries = reinterpret_cast<const Entry*>(reader.cursor());
    auto offset = static_cast<intptr_t>(address - reinterpret_cast<uintptr_t>(index));
    if (!count || entries->function > offset) return nullptr;
    while (count > 1) {
        size_t half = count / 2;
        entries += entries[half].function <= offset ? half : 0;
        count -= half;
    }
    return index + entries->description;
}

}
