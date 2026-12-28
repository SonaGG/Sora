#pragma once

#include "Format.h"
#include "Reader.h"
#include "llvm/ADT/SmallVector.h"

namespace sora {

struct RelocationRecord {
    uint32_t offset;
    uint32_t target;
    RelocationKind kind;

    bool isShort() const { return kind != RelocationKind::Global64; }
    uint32_t end() const { return offset + (isShort() ? 4 : 8); }
};

struct GlobalRecord {
    llvm::StringRef name;
    llvm::StringRef bytes;
    uint32_t flags;
    uint32_t alignment;
    llvm::SmallVector<RelocationRecord, 0> relocations;

    static GlobalRecord read(Reader& reader) {
        GlobalRecord record;
        record.name = reader.string();
        record.flags = reader.word();
        record.alignment = reader.word();
        record.bytes = reader.string();
        uint32_t count = reader.word();
        for (uint32_t index = 0; index < count && !reader.failed(); ++index) {
            uint32_t offset = reader.word();
            uint32_t target = reader.word();
            record.relocations.push_back({offset, target, static_cast<RelocationKind>(reader.word())});
        }
        return record;
    }
};

}
