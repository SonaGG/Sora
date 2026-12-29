#pragma once

#include <string>
#include <vector>

#include "sora_llvm.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/IR/InstrTypes.h"
#include "llvm/IR/Module.h"
#include "llvm/IR/ValueHandle.h"

namespace sora {

class ForeignLinker {
public:
    explicit ForeignLinker(llvm::Module& module);
    std::string link(llvm::ArrayRef<SoraBitcode> libraries);

private:
    struct Binding {
        llvm::Function* placeholder;
        llvm::WeakTrackingVH target;
    };

    std::string linkLibrary(const SoraBitcode& library);
    void internalize();
    void importDirectly();
    llvm::Function* declare(const llvm::Function& placeholder);
    std::string redirect(const Binding& binding);
    std::string rewrite(llvm::CallBase& call, llvm::Function& target);

    llvm::Module& module_;
    std::vector<Binding> bindings_;
    llvm::SmallPtrSet<llvm::GlobalValue*, 16> defined_;
};

}
