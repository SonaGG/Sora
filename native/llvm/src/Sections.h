#pragma once

#include "llvm/ADT/StringRef.h"

namespace llvm {

class AsmPrinter;
class MCSection;

}

namespace sora {

llvm::MCSection* dataSection(llvm::AsmPrinter& printer, llvm::StringRef name);

}
