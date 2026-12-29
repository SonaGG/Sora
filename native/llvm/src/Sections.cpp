#include "Sections.h"

#include "llvm/BinaryFormat/COFF.h"
#include "llvm/BinaryFormat/ELF.h"
#include "llvm/BinaryFormat/MachO.h"
#include "llvm/CodeGen/AsmPrinter.h"
#include "llvm/MC/MCContext.h"
#include "llvm/MC/MCSectionCOFF.h"
#include "llvm/MC/MCSectionELF.h"
#include "llvm/MC/MCSectionMachO.h"
#include "llvm/MC/MCStreamer.h"
#include "llvm/Target/TargetMachine.h"

namespace sora {

namespace {

llvm::MCSection* dataSection(llvm::AsmPrinter& printer, llvm::StringRef name) {
    auto& context = printer.OutContext;
    auto& triple = printer.TM.getTargetTriple();
    if (triple.isOSBinFormatCOFF()) {
        return context.getCOFFSection(("." + name).str(), llvm::COFF::IMAGE_SCN_CNT_INITIALIZED_DATA | llvm::COFF::IMAGE_SCN_MEM_READ);
    }
    if (triple.isOSBinFormatMachO()) {
        return context.getMachOSection("__DATA_CONST", ("__" + name).str(), llvm::MachO::S_ATTR_NO_DEAD_STRIP,
                                       llvm::SectionKind::getReadOnlyWithRel());
    }
    return context.getELFSection(name, llvm::ELF::SHT_PROGBITS, llvm::ELF::SHF_ALLOC);
}

}

void openDataSection(llvm::AsmPrinter& printer, llvm::StringRef name) {
    auto& stream = *printer.OutStreamer;
    stream.switchSection(dataSection(printer, name));
    stream.emitValueToAlignment(llvm::Align(4));
    auto& triple = printer.TM.getTargetTriple();
    if (triple.isOSBinFormatMachO() && !triple.isAArch64()) stream.emitLabel(printer.OutContext.createLinkerPrivateTempSymbol());
}

}
