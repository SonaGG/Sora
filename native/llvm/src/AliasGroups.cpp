#include "AliasGroups.h"

#include "llvm/IR/Metadata.h"

namespace sora {

bool belongsTo(const llvm::Instruction& access, uint32_t group) {
    auto* tag = access.getMetadata(llvm::LLVMContext::MD_tbaa);
    if (!tag) return false;
    auto* type = llvm::cast<llvm::MDNode>(tag->getOperand(0));
    return llvm::cast<llvm::MDString>(type->getOperand(0))->getString() == std::to_string(group);
}

}
