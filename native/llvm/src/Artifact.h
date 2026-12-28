#pragma once

#include "flint_llvm.h"
#include "llvm/ADT/StringRef.h"

namespace flint {

void publish(FlintArtifact& artifact, llvm::StringRef contents, bool failed);

}
