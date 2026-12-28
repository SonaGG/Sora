#pragma once

#include <memory>

#include "llvm/CodeGen/AsmPrinterHandler.h"

namespace llvm {

class AsmPrinter;

}

namespace sora {

std::unique_ptr<llvm::AsmPrinterHandler> createTracePrinter(llvm::AsmPrinter& printer);

}
