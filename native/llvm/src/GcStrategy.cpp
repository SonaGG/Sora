#include "Format.h"
#include "llvm/IR/DerivedTypes.h"
#include "llvm/IR/GCStrategy.h"

namespace flint {

namespace {

class PreciseGcStrategy : public llvm::GCStrategy {
public:
    PreciseGcStrategy() {
        UseStatepoints = true;
        UseRS4GC = true;
        NeededSafePoints = false;
        UsesMetadata = false;
    }

    std::optional<bool> isGCManagedPointer(const llvm::Type* type) const override {
        return llvm::cast<llvm::PointerType>(type)->getAddressSpace() == kManagedAddressSpace;
    }
};

llvm::GCRegistry::Add<PreciseGcStrategy> registration(kGcName, "flint precise collector");

}

}
