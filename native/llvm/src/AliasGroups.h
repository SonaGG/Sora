#pragma once

#include "llvm/IR/Instructions.h"

namespace sora {

bool belongsTo(const llvm::LoadInst& load, uint32_t group);

}
