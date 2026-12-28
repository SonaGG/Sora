#include "DebugEmission.h"

#include "llvm/CodeGen/CodeGenTargetMachineImpl.h"
#include "llvm/CodeGen/MachineModuleInfo.h"
#include "llvm/CodeGen/Passes.h"
#include "llvm/CodeGen/TargetPassConfig.h"
#include "llvm/IR/LegacyPassManager.h"

namespace sora {

bool addDebugEmission(llvm::TargetMachine& machine, llvm::legacy::PassManagerBase& passes, llvm::raw_pwrite_stream& stream,
                      llvm::CodeGenFileType type) {
    auto* config = machine.createPassConfig(passes);
    config->setDisableVerify(true);
    config->setEnableTailMerge(false);
    passes.add(config);
    auto* information = new llvm::MachineModuleInfoWrapperPass(&machine);
    passes.add(information);
    if (config->addISelPasses()) return true;
    config->addMachinePasses();
    config->setInitialized();
    auto& target = static_cast<llvm::CodeGenTargetMachineImpl&>(machine);
    if (target.addAsmPrinter(passes, stream, nullptr, type, information->getMMI().getContext())) return true;
    passes.add(llvm::createFreeMachineFunctionPass());
    return false;
}

}
