#pragma once

#include <vector>

#include "FunctionRecord.h"
#include "llvm/IR/DIBuilder.h"

namespace sora {

class DebugBuilder {
public:
    DebugBuilder(llvm::Module& module, std::vector<llvm::StringRef> symbols, bool debuggable);

    std::vector<llvm::DILocation*> locate(const FunctionRecord& record, llvm::Function& function);
    void finish() { builder_.finalize(); }

private:
    llvm::DIFile* file(uint32_t symbol);
    llvm::DISubprogram* subprogram(uint32_t name, uint32_t file, uint32_t line, llvm::StringRef linkageName, bool isHidden);
    llvm::DISubprogram* inlined(uint32_t name, uint32_t file, uint32_t line, bool isHidden);

    llvm::DIBuilder builder_;
    std::vector<llvm::StringRef> symbols_;
    llvm::DICompileUnit* unit_ = nullptr;
    llvm::DISubroutineType* type_ = nullptr;
    llvm::DenseMap<uint32_t, llvm::DIFile*> files_;
    llvm::DenseMap<std::pair<uint32_t, uint32_t>, llvm::DISubprogram*> inlined_;
};

}
