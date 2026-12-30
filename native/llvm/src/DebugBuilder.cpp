#include "DebugBuilder.h"

#include "llvm/BinaryFormat/Dwarf.h"
#include "llvm/IR/Module.h"

namespace sora {

namespace {

constexpr size_t kScopeWords = 5;
constexpr size_t kPositionWords = 3;
constexpr unsigned kDwarfVersion = 4;

llvm::DILocation* distinct(const llvm::DILocation& location) {
    return llvm::DILocation::getDistinct(location.getContext(), location.getLine(), location.getColumn(), location.getScope(),
                                         location.getInlinedAt());
}

}

DebugBuilder::DebugBuilder(llvm::Module& module, std::vector<llvm::StringRef> symbols, bool debuggable)
    : builder_(module), symbols_(std::move(symbols)) {
    module.addModuleFlag(llvm::Module::Warning, "Debug Info Version", llvm::DEBUG_METADATA_VERSION);
    module.addModuleFlag(llvm::Module::Warning, "Dwarf Version", kDwarfVersion);
    auto* source = builder_.createFile(module.getModuleIdentifier(), module.getTargetTriple().isOSBinFormatMachO() ? "/" : "");
    unit_ = builder_.createCompileUnit(llvm::dwarf::DW_LANG_Kotlin, source, "Sora", false, "", 0, "", debuggable ? llvm::DICompileUnit::FullDebug : llvm::DICompileUnit::NoDebug, 0, true, false,
                                       llvm::DICompileUnit::DebugNameTableKind::None);
    type_ = builder_.createSubroutineType(builder_.getOrCreateTypeArray({}));
}

std::vector<llvm::DILocation*> DebugBuilder::locate(const FunctionRecord& record, llvm::Function& function) {
    if (record.scopes.empty()) return {};
    std::vector<llvm::DISubprogram*> scopes(record.scopes.size() / kScopeWords);
    std::vector<llvm::DILocation*> calls(scopes.size());
    std::vector<llvm::DILocation*> locations(record.positions.size() / kPositionWords);
    auto* own = subprogram(record.scopes[0], record.scopes[1], record.scopes[2], function.getName(), record.scopes[4]);
    function.setSubprogram(own);
    for (size_t index = 0; index < locations.size(); ++index) {
        auto position = record.positions.slice(index * kPositionWords, kPositionWords);
        auto*& scope = scopes[position[0]];
        auto words = record.scopes.slice(position[0] * kScopeWords, kScopeWords);
        auto*& call = calls[position[0]];
        if (!scope) {
            scope = position[0] == 0 ? own : inlined(words[0], words[1], words[2], words[4]);
            if (position[0] != 0) call = distinct(*locations[words[3]]);
        }
        locations[index] = llvm::DILocation::get(function.getContext(), position[1], position[2], scope, call);
    }
    std::vector<llvm::DILocation*> result;
    result.reserve(record.locations.size());
    for (uint32_t location : record.locations) result.push_back(locations[location]);
    return result;
}

llvm::DIFile* DebugBuilder::file(uint32_t symbol) {
    auto*& file = files_[symbol];
    if (!file) {
        auto path = symbols_[symbol];
        auto separator = path.find_last_of("/\\");
        bool hasDirectory = separator != llvm::StringRef::npos;
        file = builder_.createFile(hasDirectory ? path.drop_front(separator + 1) : path, hasDirectory ? path.take_front(separator) : "");
    }
    return file;
}

llvm::DISubprogram* DebugBuilder::subprogram(uint32_t name, uint32_t source, uint32_t line, llvm::StringRef linkageName,
                                               bool isHidden) {
    auto* origin = file(source);
    return builder_.createFunction(origin, symbols_[name], linkageName, origin, line, type_, line, isHidden ? llvm::DINode::FlagArtificial : llvm::DINode::FlagZero,
                                   llvm::DISubprogram::SPFlagDefinition | llvm::DISubprogram::SPFlagLocalToUnit);
}

llvm::DISubprogram* DebugBuilder::inlined(uint32_t name, uint32_t source, uint32_t line, bool isHidden) {
    auto*& function = inlined_[{name, source}];
    if (!function) function = subprogram(name, source, line, "", isHidden);
    return function;
}

}
