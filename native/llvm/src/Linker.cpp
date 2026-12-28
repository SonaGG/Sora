#include <mutex>
#include <string>

#include "Artifact.h"
#include "lld/Common/Driver.h"
#include "llvm/Support/raw_ostream.h"

LLD_HAS_DRIVER(mingw)
LLD_HAS_DRIVER(elf)
LLD_HAS_DRIVER(macho)

void flint_link(const char* const* arguments, uint32_t count, FlintArtifact* result) {
    static std::mutex linking;
    std::lock_guard<std::mutex> lock(linking);
    constexpr lld::DriverDef drivers[] = {{lld::MinGW, &lld::mingw::link}, {lld::Gnu, &lld::elf::link}, {lld::Darwin, &lld::macho::link}};
    std::string messages;
    llvm::raw_string_ostream stream(messages);
    auto status = lld::lldMain({arguments, count}, stream, stream, drivers);
    flint::publish(*result, messages, status.retCode != 0 || !status.canRunAgain);
}
