#include <cstdlib>
#include <cstring>

#include "Format.h"
#include "ModuleBuilder.h"
#include "Pipeline.h"
#include "Target.h"
#include "flint_llvm.h"
#include "llvm/Bitcode/BitcodeReader.h"
#include "llvm/Bitcode/BitcodeWriter.h"
#include "llvm/IR/LegacyPassManager.h"

namespace flint {

namespace {

void publish(FlintArtifact& artifact, llvm::StringRef contents, bool failed) {
    artifact.data = static_cast<uint8_t*>(std::malloc(contents.size() + 1));
    std::memcpy(artifact.data, contents.data(), contents.size());
    artifact.data[contents.size()] = 0;
    artifact.size = contents.size();
    artifact.failed = failed;
}

std::string emit(llvm::Module& module, llvm::TargetMachine& machine, OutputKind kind, llvm::SmallVectorImpl<char>& output) {
    llvm::raw_svector_ostream stream(output);
    if (kind == OutputKind::Ir) {
        module.print(stream, nullptr);
        return {};
    }
    if (kind == OutputKind::Bitcode) {
        llvm::WriteBitcodeToFile(module, stream);
        return {};
    }
    auto type = kind == OutputKind::Assembly ? llvm::CodeGenFileType::AssemblyFile : llvm::CodeGenFileType::ObjectFile;
    llvm::legacy::PassManager passes;
    if (machine.addPassesToEmitFile(passes, stream, nullptr, type)) return "target cannot emit this output";
    passes.run(module);
    return {};
}

template <typename Load>
void compile(const FlintOptions& options, FlintArtifact& result, Load load) {
    initializeTargets();
    std::string error;
    auto* machine = targetMachine(options, error);
    if (!machine) return publish(result, error, true);
    llvm::LLVMContext context;
    auto module = load(context, *machine, error);
    if (!module) return publish(result, error.empty() ? "malformed module" : error, true);
    llvm::SmallVector<char, 0> output;
    auto kind = static_cast<OutputKind>(options.outputKind);
    error = kind == OutputKind::Bitcode ? std::string() : optimize(*module, *machine, options.optimizationLevel, options.compressedShift);
    if (error.empty()) error = emit(*module, *machine, kind, output);
    if (!error.empty()) return publish(result, error, true);
    publish(result, {output.data(), output.size()}, false);
}

}

}

void flint_compile(const uint8_t* module, uint64_t size, const FlintOptions* options, FlintArtifact* result) {
    flint::compile(*options, *result, [&](llvm::LLVMContext& context, llvm::TargetMachine& machine, std::string&) {
        flint::Reader reader(module, size);
        return flint::ModuleBuilder(context, reader).build(machine.getTargetTriple(), machine.createDataLayout());
    });
}

void flint_compile_bitcode(const uint8_t* bitcode, uint64_t size, const FlintOptions* options, FlintArtifact* result) {
    flint::compile(*options, *result, [&](llvm::LLVMContext& context, llvm::TargetMachine&, std::string& error) {
        llvm::MemoryBufferRef buffer({reinterpret_cast<const char*>(bitcode), size}, "module");
        auto module = llvm::parseBitcodeFile(buffer, context);
        if (module) return std::move(*module);
        error = llvm::toString(module.takeError());
        return std::unique_ptr<llvm::Module>();
    });
}

void flint_release(FlintArtifact* artifact) {
    std::free(artifact->data);
    artifact->data = nullptr;
}
