#pragma once

#include "llvm/IR/Module.h"

namespace sora {

void expandObjectiveReferences(llvm::Module& module);

}
