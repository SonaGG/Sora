#include "Artifact.h"
#include "DebugEmission.h"
#include "ExchangeLowering.h"
#include "ForeignLinker.h"
#include "ForeignTransitions.h"
#include "Format.h"
#include "FrameEstimate.h"
#include "ImageAddresses.h"
#include "ModuleBuilder.h"
#include "Pipeline.h"
#include "SharedLibrary.h"
#include "Target.h"
#include "sora_llvm.h"
#include "llvm/Bitcode/BitcodeReader.h"
#include "llvm/Bitcode/BitcodeWriter.h"
#include "llvm/IR/DiagnosticInfo.h"
#include "llvm/IR/DiagnosticPrinter.h"
#include "llvm/IR/LegacyPassManager.h"

namespace sora {

namespace {

std::string emit(llvm::Module& module, llvm::TargetMachine& machine, OutputKind kind, unsigned level, llvm::SmallVectorImpl<char>& output) {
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
    bool failed = level == 0 ? addDebugEmission(machine, passes, stream, type) : machine.addPassesToEmitFile(passes, stream, nullptr, type);
    if (failed) return "target cannot emit this output";
    passes.run(module);
    return {};
}

void recordFailure(const llvm::DiagnosticInfo* diagnostic, void* failures) {
    if (diagnostic->getSeverity() != llvm::DS_Error) return;
    llvm::raw_string_ostream stream(*static_cast<std::string*>(failures));
    llvm::DiagnosticPrinterRawOStream printer(stream);
    diagnostic->print(printer);
    stream << '\n';
}

template <typename Load>
void compile(const SoraOptions& options, SoraArtifact& result, Load load) {
    initializeTargets();
    std::string error;
    auto* machine = targetMachine(options, false, error);
    if (!machine) return publish(result, error, true);
    std::string failures;
    llvm::LLVMContext context;
    context.setDiagnosticHandlerCallBack(recordFailure, &failures);
    auto module = load(context, *machine, error);
    if (!module) return publish(result, error.empty() ? "malformed module" : error, true);
    llvm::SmallVector<char, 0> output;
    auto kind = static_cast<OutputKind>(options.outputKind);
    error = kind == OutputKind::Bitcode ? std::string() : optimize(*module, *machine, options.optimizationLevel, options.compressedShift, options.vectorLevel, options.collects);
    if (options.optimizationLevel == 0 && needsSharedSlots(*module)) machine = targetMachine(options, true, error);
    if (error.empty() && kind != OutputKind::Bitcode) {
        relocateImageAddresses(*module, options.shared);
        if (options.shared) prepareSharedLibrary(*module);
        if (options.optimizationLevel == 0) lowerExchanges(*module, *machine);
    }
    if (error.empty()) error = emit(*module, *machine, kind, options.optimizationLevel, output);
    if (error.empty()) error = failures;
    if (!error.empty()) return publish(result, error, true);
    publish(result, {output.data(), output.size()}, false);
}

}

}

void sora_compile(const uint8_t* module, uint64_t size, const SoraBitcode* libraries, uint32_t libraryCount, const SoraOptions* options,
                  SoraArtifact* result) {
    sora::compile(*options, *result, [&](llvm::LLVMContext& context, llvm::TargetMachine& machine, std::string& error) {
        sora::Reader reader(module, size);
        auto program = sora::ModuleBuilder(context, reader, options->debuggable).build(machine.getTargetTriple(), machine.createDataLayout());
        if (program) error = sora::ForeignLinker(*program).link({libraries, libraryCount});
        if (program && error.empty()) sora::ForeignTransitions(*program, options->collects).place();
        return error.empty() ? std::move(program) : nullptr;
    });
}

void sora_compile_bitcode(const uint8_t* bitcode, uint64_t size, const SoraOptions* options, SoraArtifact* result) {
    sora::compile(*options, *result, [&](llvm::LLVMContext& context, llvm::TargetMachine& machine, std::string& error) {
        llvm::MemoryBufferRef buffer({reinterpret_cast<const char*>(bitcode), size}, "module");
        auto module = llvm::parseBitcodeFile(buffer, context);
        if (module) {
            (*module)->setTargetTriple(machine.getTargetTriple());
            (*module)->setDataLayout(machine.createDataLayout());
            return std::move(*module);
        }
        error = llvm::toString(module.takeError());
        return std::unique_ptr<llvm::Module>();
    });
}
