#pragma once

#include "Format.h"
#include "Reader.h"

namespace sora {

struct FunctionRecord {
    llvm::StringRef name;
    uint32_t flags = 0;
    Type returnType = Type::Void;
    llvm::ArrayRef<uint32_t> parameterTypes;
    llvm::ArrayRef<uint32_t> copies;
    llvm::ArrayRef<uint32_t> results;
    llvm::ArrayRef<uint32_t> heads;
    llvm::ArrayRef<uint32_t> first;
    llvm::ArrayRef<uint32_t> second;
    llvm::ArrayRef<uint32_t> third;
    llvm::ArrayRef<uint32_t> blockStarts;
    llvm::ArrayRef<uint32_t> extra;
    llvm::ArrayRef<uint32_t> scopes;
    llvm::ArrayRef<uint32_t> positions;
    llvm::ArrayRef<uint32_t> locations;

    static FunctionRecord read(Reader& reader);

    Op op(uint32_t index) const { return static_cast<Op>(heads[index] & 0xFF); }
    Type type(uint32_t index) const { return static_cast<Type>(heads[index] >> 8 & 0xFF); }
    uint32_t detail(uint32_t index) const { return heads[index] >> 16; }
    uint32_t blockEnd(uint32_t block) const {
        return block + 1 < blockStarts.size() ? blockStarts[block + 1] : static_cast<uint32_t>(heads.size());
    }
};

}
