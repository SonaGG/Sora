#include "Format.h"
#include "llvm/ADT/MapVector.h"
#include "llvm/ADT/StringMap.h"
#include "llvm/BinaryFormat/COFF.h"
#include "llvm/BinaryFormat/ELF.h"
#include "llvm/BinaryFormat/MachO.h"
#include "llvm/CodeGen/AsmPrinter.h"
#include "llvm/CodeGen/GCMetadataPrinter.h"
#include "llvm/CodeGen/StackMaps.h"
#include "llvm/MC/MCContext.h"
#include "llvm/MC/MCSectionCOFF.h"
#include "llvm/MC/MCSectionELF.h"
#include "llvm/MC/MCSectionMachO.h"
#include "llvm/MC/MCStreamer.h"
#include "llvm/Support/LEB128.h"
#include "llvm/Support/raw_ostream.h"
#include "llvm/Target/TargetMachine.h"

namespace sora {

namespace {

using Location = llvm::StackMaps::Location;
using Slot = std::tuple<uint16_t, uint16_t, int32_t>;

constexpr unsigned kStatepointConstants = 3;

class StackMapPrinter : public llvm::GCMetadataPrinter {
public:
    bool emitStackMaps(llvm::StackMaps& maps, llvm::AsmPrinter& printer) override {
        auto& callSites = maps.getCSInfos();
        if (callSites.empty()) return true;
        stackPointer_ = printer.TM.getTargetTriple().isAArch64() ? 31 : 7;
        encode(maps);
        auto& stream = *printer.OutStreamer;
        stream.switchSection(section(printer));
        stream.emitValueToAlignment(llvm::Align(4));
        stream.emitInt32(recordCount_);
        stream.emitInt32(functions_.size());
        stream.emitInt32(maps_.size());
        stream.emitBinaryData(maps_);
        for (auto& function : functions_) emit(function, printer);
        functions_.clear();
        maps_.clear();
        offsets_.clear();
        recordCount_ = 0;
        return true;
    }

private:
    struct Record {
        const llvm::MCExpr* offset;
        uint32_t map;
    };

    struct Function {
        const llvm::MCSymbol* symbol;
        std::vector<Record> records;
    };

    static bool holdsReference(const Location& location) {
        return location.Type == Location::Register || location.Type == Location::Indirect;
    }

    static Slot slotOf(const Location& location) {
        return {location.Type, location.Reg, location.Type == Location::Register ? 0 : location.Offset};
    }

    static llvm::MCSection* section(llvm::AsmPrinter& printer) {
        auto& context = printer.OutContext;
        auto& triple = printer.TM.getTargetTriple();
        if (triple.isOSBinFormatCOFF()) {
            return context.getCOFFSection(".gcmaps", llvm::COFF::IMAGE_SCN_CNT_INITIALIZED_DATA | llvm::COFF::IMAGE_SCN_MEM_READ);
        }
        if (triple.isOSBinFormatMachO()) {
            return context.getMachOSection("__DATA_CONST", "__gcmaps", llvm::MachO::S_ATTR_NO_DEAD_STRIP, llvm::SectionKind::getReadOnlyWithRel());
        }
        return context.getELFSection("gcmaps", llvm::ELF::SHT_PROGBITS, llvm::ELF::SHF_ALLOC);
    }

    void encode(llvm::StackMaps& maps) {
        auto callSite = maps.getCSInfos().begin();
        for (auto& [symbol, information] : maps.getFnInfos()) {
            Function function{symbol, {}};
            for (uint64_t index = 0; index < information.RecordCount; ++index, ++callSite) {
                if (auto map = mapOf(callSite->Locations)) function.records.push_back({callSite->CSOffsetExpr, *map});
            }
            recordCount_ += function.records.size();
            if (!function.records.empty()) functions_.push_back(std::move(function));
        }
    }

    std::optional<uint32_t> mapOf(const llvm::StackMaps::LocationVec& locations) {
        llvm::MapVector<Slot, uint32_t> bases;
        llvm::MapVector<Slot, Slot> derived;
        for (size_t index = kStatepointConstants + locations[2].Offset; index + 1 < locations.size(); index += 2) {
            auto& base = locations[index];
            auto& value = locations[index + 1];
            if (!holdsReference(base)) continue;
            bases.insert({slotOf(base), bases.size()});
            if (holdsReference(value) && slotOf(value) != slotOf(base)) derived.insert({slotOf(value), slotOf(base)});
        }
        if (bases.empty()) return std::nullopt;
        std::string bytes;
        llvm::raw_string_ostream stream(bytes);
        llvm::encodeULEB128(bases.size() << 1 | !derived.empty(), stream);
        for (auto& [slot, index] : bases) write(slot, stream);
        if (!derived.empty()) llvm::encodeULEB128(derived.size(), stream);
        for (auto& [slot, base] : derived) {
            write(slot, stream);
            llvm::encodeULEB128(bases.lookup(base), stream);
        }
        auto [entry, isNew] = offsets_.try_emplace(bytes, maps_.size());
        if (isNew) maps_ += bytes;
        return entry->second;
    }

    void write(const Slot& slot, llvm::raw_ostream& stream) const {
        auto [type, base, offset] = slot;
        bool isRegister = type == Location::Register;
        if (!isRegister && base == stackPointer_ && offset >= 0 && offset % 8 == 0) {
            llvm::encodeULEB128(static_cast<uint64_t>(offset) / 8 << 1, stream);
            return;
        }
        llvm::encodeULEB128(static_cast<uint64_t>(base) << 2 | isRegister << 1 | 1, stream);
        if (!isRegister) llvm::encodeSLEB128(offset, stream);
    }

    static void emit(const Function& function, llvm::AsmPrinter& printer) {
        auto& stream = *printer.OutStreamer;
        auto& context = printer.OutContext;
        auto* here = context.createTempSymbol();
        stream.emitLabel(here);
        auto* target = llvm::MCSymbolRefExpr::create(function.symbol, context);
        stream.emitValue(llvm::MCBinaryExpr::createSub(target, llvm::MCSymbolRefExpr::create(here, context), context), 4);
        stream.emitULEB128IntValue(function.records.size());
        const llvm::MCExpr* previous = nullptr;
        for (auto& record : function.records) {
            stream.emitULEB128Value(previous ? llvm::MCBinaryExpr::createSub(record.offset, previous, context) : record.offset);
            stream.emitULEB128IntValue(record.map);
            previous = record.offset;
        }
    }

    uint16_t stackPointer_ = 0;
    uint32_t recordCount_ = 0;
    std::vector<Function> functions_;
    std::string maps_;
    llvm::StringMap<uint32_t> offsets_;
};

llvm::GCMetadataPrinterRegistry::Add<StackMapPrinter> registration(kGcName, "sora stack maps");

}

}
