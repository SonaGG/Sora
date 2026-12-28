#pragma once

#include "llvm/Support/raw_ostream.h"
#include "llvm/Target/TargetMachine.h"

namespace sora {

bool addDebugEmission(llvm::TargetMachine& machine, llvm::legacy::PassManagerBase& passes, llvm::raw_pwrite_stream& stream,
                      llvm::CodeGenFileType type);

}
