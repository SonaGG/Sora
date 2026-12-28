#pragma once

#include "sora_llvm.h"
#include "llvm/ADT/StringRef.h"

namespace sora {

void publish(SoraArtifact& artifact, llvm::StringRef contents, bool failed);

}
