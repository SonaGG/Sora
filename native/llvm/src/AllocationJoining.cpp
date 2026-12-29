#include "Allocations.h"
#include "CollectionPoints.h"
#include "Format.h"
#include "llvm/ADT/SetVector.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/Instructions.h"

namespace sora {

namespace {

llvm::CallInst* allocationOnlyIn(llvm::Value* value, const llvm::PHINode& phi) {
    auto* call = llvm::dyn_cast<llvm::CallInst>(value);
    if (!call || !isCallTo(*call, kNewName)) return nullptr;
    return llvm::all_of(call->users(), [&](auto* user) { return user == &phi; }) ? call : nullptr;
}

bool join(llvm::PHINode& phi) {
    llvm::SmallSetVector<llvm::CallInst*, 4> allocations;
    for (llvm::Value* value : phi.incoming_values()) {
        auto* allocation = allocationOnlyIn(value, phi);
        if (!allocation) return false;
        allocations.insert(allocation);
    }
    auto* first = allocations.front();
    auto isSame = [&](llvm::CallInst* other) { return llvm::equal(first->args(), other->args()); };
    auto place = phi.getParent()->getFirstInsertionPt();
    if (place == phi.getParent()->end() || !llvm::all_of(allocations, isSame)) return false;
    if (!mayCollectAt(*place, &phi)) return false;
    auto* joined = first->clone();
    joined->insertBefore(place);
    phi.replaceAllUsesWith(joined);
    phi.eraseFromParent();
    for (auto* allocation : allocations) allocation->eraseFromParent();
    return true;
}

}

bool joinAllocations(llvm::Function& function) {
    llvm::SmallVector<llvm::PHINode*, 16> phis;
    for (auto& block : function) {
        for (auto& phi : block.phis()) {
            if (phi.getType()->isPointerTy() && phi.getType()->getPointerAddressSpace() == kManagedAddressSpace) phis.push_back(&phi);
        }
    }
    bool isChanged = false;
    for (auto* phi : phis) isChanged |= join(*phi);
    return isChanged;
}

}
