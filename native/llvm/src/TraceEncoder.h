#pragma once

#include <map>
#include <string>

#include "llvm/ADT/StringMap.h"
#include "llvm/IR/DebugInfoMetadata.h"

namespace sora {

class TraceEncoder {
public:
    struct Position {
        uint32_t scope = 0;
        uint32_t line = 0;

        bool isKnown() const { return scope != 0; }
    };

    Position encode(const llvm::DILocation* location);
    llvm::StringRef scopes() const { return scopes_; }
    llvm::StringRef strings() const { return strings_; }

private:
    uint32_t string(llvm::StringRef text);

    std::string scopes_;
    std::string strings_;
    llvm::StringMap<uint32_t> stringOffsets_;
    std::map<std::tuple<const llvm::DISubprogram*, uint32_t, uint32_t>, uint32_t> scopeOffsets_;
};

}
