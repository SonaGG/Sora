#pragma once

#include <map>
#include <tuple>

#include "ThreadState.h"
#include "llvm/Analysis/TargetLibraryInfo.h"
#include "llvm/IR/Module.h"

namespace sora {

class ForeignTransitions {
public:
    ForeignTransitions(llvm::Module& module, bool collects);
    void place();

private:
    using Key = std::tuple<llvm::Value*, llvm::FunctionType*, llvm::FunctionType*, void*>;

    bool isForeign(const llvm::CallBase& call) const;
    bool isQuick(llvm::Function& function);
    bool hasQuickBody(llvm::Function& function);
    void route(llvm::CallBase& call);
    llvm::Function* wrapper(llvm::CallBase& call, llvm::FunctionType* type);
    void wrapCallback(llvm::Function& function);

    llvm::Module& module_;
    bool collects_;
    ThreadState state_;
    llvm::TargetLibraryInfoImpl libraryFunctions_;
    llvm::TargetLibraryInfo library_;
    std::map<Key, llvm::Function*> wrappers_;
    llvm::DenseMap<llvm::Function*, bool> quick_;
};

}
