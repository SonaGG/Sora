#pragma once

#include "llvm/ADT/StringRef.h"

namespace llvm {

class AsmPrinter;

}

namespace sora {

void openDataSection(llvm::AsmPrinter& printer, llvm::StringRef name);

}
