#include "Target.h"

#include <mutex>
#include <unordered_map>

#include "llvm/MC/TargetRegistry.h"
#include "llvm/Support/CommandLine.h"
#include "llvm/Support/ErrorHandling.h"
#include "llvm/Support/TargetSelect.h"

namespace sora {

namespace {

constexpr unsigned kLoopAlignment = 16;

llvm::CodeGenOptLevel codegenLevel(uint32_t level, bool sharesSlots) {
    if (level == 0) return sharesSlots ? llvm::CodeGenOptLevel::Less : llvm::CodeGenOptLevel::None;
    return level == 3 ? llvm::CodeGenOptLevel::Aggressive : llvm::CodeGenOptLevel::Default;
}

llvm::Reloc::Model relocationModel(const llvm::Triple& triple, bool shared) {
    return triple.isOSBinFormatELF() && !shared ? llvm::Reloc::Static : llvm::Reloc::PIC_;
}

std::string cacheKey(const SoraOptions& options, bool sharesSlots) {
    std::string key = options.triple;
    key.append("|").append(options.cpu).append("|").append(options.features);
    return key.append("|").append(std::to_string(options.optimizationLevel)).append(sharesSlots ? "|slots" : "").append(options.shared ? "|shared" : "");
}

bool needsGreedyAllocation(const llvm::Triple& triple) { return triple.isOSBinFormatELF() || triple.isOSBinFormatMachO(); }

template <typename Value>
void setDefault(llvm::StringRef name, Value value) {
    auto* option = llvm::cl::getRegisteredOptions().lookup(name);
    if (!option) llvm::report_fatal_error("LLVM has no option " + name);
    static_cast<llvm::cl::opt<Value>*>(option)->setInitialValue(value);
}

}

void initializeTargets() {
    static std::once_flag initialized;
    std::call_once(initialized, [] {
        LLVMInitializeX86TargetInfo();
        LLVMInitializeX86Target();
        LLVMInitializeX86TargetMC();
        LLVMInitializeX86AsmPrinter();
        LLVMInitializeX86AsmParser();
        LLVMInitializeAArch64TargetInfo();
        LLVMInitializeAArch64Target();
        LLVMInitializeAArch64TargetMC();
        LLVMInitializeAArch64AsmPrinter();
        LLVMInitializeAArch64AsmParser();
        setDefault<unsigned>("max-registers-for-gc-values", 8);
        setDefault<bool>("fixup-allow-gcptr-in-csr", true);
        setDefault<bool>("simplifycfg-merge-compatible-invokes", false);
    });
}

llvm::TargetMachine* targetMachine(const SoraOptions& options, bool sharesSlots, std::string& error) {
    thread_local std::unordered_map<std::string, std::unique_ptr<llvm::TargetMachine>> machines;
    auto& machine = machines[cacheKey(options, sharesSlots)];
    if (!machine) {
        llvm::Triple triple(options.triple);
        auto* target = llvm::TargetRegistry::lookupTarget(triple, error);
        if (!target) return nullptr;
        llvm::TargetOptions settings;
        if (triple.isAArch64() && !triple.isOSWindows() && (options.optimizationLevel == 2 || options.optimizationLevel == 3)) settings.LoopAlignment = kLoopAlignment;
        settings.DataSections = true;
        settings.UniqueSectionNames = false;
        settings.EmulatedTLS = false;
        settings.UseInitArray = true;
        settings.TrapUnreachable = triple.isOSBinFormatELF();
        settings.NoTrapAfterNoreturn = true;
        machine.reset(target->createTargetMachine(triple, options.cpu, options.features, settings, relocationModel(triple, options.shared),
                                                  llvm::CodeModel::Small, codegenLevel(options.optimizationLevel, sharesSlots || needsGreedyAllocation(triple))));
        machine->setGlobalISel(false);
        if (triple.isAArch64() && options.optimizationLevel == 0) machine->setFastISel(true);
    }
    return machine.get();
}

}
