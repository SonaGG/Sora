#include "Artifact.h"

#include <cstdlib>
#include <cstring>

namespace flint {

void publish(FlintArtifact& artifact, llvm::StringRef contents, bool failed) {
    artifact.data = static_cast<uint8_t*>(std::malloc(contents.size() + 1));
    std::memcpy(artifact.data, contents.data(), contents.size());
    artifact.data[contents.size()] = 0;
    artifact.size = contents.size();
    artifact.failed = failed;
}

}

void flint_release(FlintArtifact* artifact) {
    std::free(artifact->data);
    artifact->data = nullptr;
}
