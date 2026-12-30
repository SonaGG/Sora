#pragma once

#include "llvm/IR/Instructions.h"

namespace sora {

bool belongsTo(const llvm::Instruction& access, uint32_t group);

}
