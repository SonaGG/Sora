#include "TraceEncoder.h"

#include "llvm/Support/LEB128.h"
#include "llvm/Support/raw_ostream.h"

namespace sora {

TraceEncoder::Position TraceEncoder::encode(const llvm::DILocation* location) {
    if (!location) return {};
    auto caller = encode(location->getInlinedAt());
    auto* function = location->getScope()->getSubprogram();
    if (function->isArtificial()) return caller;
    auto [entry, isNew] = scopeOffsets_.try_emplace({function, caller.scope, caller.line}, scopes_.size() + 1);
    if (isNew) {
        auto [owner, name] = function->getName().rsplit('.');
        if (name.empty()) std::swap(owner, name);
        llvm::raw_string_ostream stream(scopes_);
        llvm::encodeULEB128(string(owner), stream);
        llvm::encodeULEB128(string(name), stream);
        llvm::encodeULEB128(string(function->getFilename()), stream);
        llvm::encodeULEB128(caller.scope, stream);
        if (caller.isKnown()) llvm::encodeULEB128(caller.line, stream);
    }
    return {entry->second, location->getLine()};
}

uint32_t TraceEncoder::string(llvm::StringRef text) {
    auto [entry, isNew] = stringOffsets_.try_emplace(text, strings_.size());
    if (isNew) strings_.append(text).push_back(0);
    return entry->second;
}

}
