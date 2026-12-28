#include "FrameDescription.h"

namespace sora {

void CommonDescription::read(const uint8_t* entry) {
    ByteReader reader(entry);
    size_t length = reader.take<uint32_t>();
    *this = {};
    address = entry;
    end = reader.cursor() + length;
    reader.skip(sizeof(uint32_t));
    bool hasByteRegister = reader.take<uint8_t>() == 1;
    auto* augmentation = reader.cursor();
    while (reader.take<uint8_t>()) {}
    codeAlignment = reader.next();
    dataAlignment = reader.nextSigned();
    returnRegister = hasByteRegister ? reader.take<uint8_t>() : reader.next();
    instructions = reader.cursor();
    if (*augmentation != 'z') return;
    hasExtraData = true;
    size_t extraSize = reader.next();
    instructions = reader.cursor() + extraSize;
    while (*++augmentation) {
        if (*augmentation == 'R') {
            pointers = PointerEncoding(reader.take<uint8_t>());
        } else if (*augmentation == 'P') {
            PointerEncoding encoding(reader.take<uint8_t>());
            personality = encoding.read(reader);
        } else if (*augmentation == 'L') {
            auto code = reader.take<uint8_t>();
            hasTable = code != PointerEncoding::kOmitted;
            table = PointerEncoding(code);
        }
    }
}

bool FrameDescription::read(const uint8_t* entry, uintptr_t address, CommonDescription& common) {
    ByteReader reader(entry);
    size_t length = reader.take<uint32_t>();
    end = reader.cursor() + length;
    auto* origin = reader.cursor();
    auto* commonEntry = origin - reader.take<uint32_t>();
    if (common.address != commonEntry) common.read(commonEntry);
    function = common.pointers.read(reader);
    if (address - function >= common.pointers.readValue(reader)) return false;
    table = 0;
    instructions = reader.cursor();
    if (!common.hasExtraData) return true;
    size_t extraSize = reader.next();
    instructions = reader.cursor() + extraSize;
    if (common.hasTable) table = common.table.read(reader);
    return true;
}

}
