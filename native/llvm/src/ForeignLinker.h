#pragma once

#include <string>
#include <vector>

#include "sora_llvm.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/IR/InstrTypes.h"
#include "llvm/IR/Module.h"

namespace sora {

class ForeignLinker {
public:
    explicit ForeignLinker(llvm::Module& module);
    std::string link(llvm::ArrayRef<SoraBitcode> libraries);

private:
    struct Binding {
        llvm::Function* placeholder;
        llvm::Function* target;
    };

    std::string linkLibrary(const SoraBitcode& library);
    void internalize();
    void importDirectly();
    std::string redirect(const Binding& binding);
    std::string rewrite(llvm::CallBase& call, llvm::Function& target);
    llvm::Function* framed(llvm::CallBase& call, llvm::Function& target);

    llvm::Module& module_;
    std::vector<Binding> bindings_;
    llvm::SmallPtrSet<llvm::GlobalValue*, 16> defined_;
};

}
