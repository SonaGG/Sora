#include "TracePrinter.h"

#include "Sections.h"
#include "TraceEncoder.h"
#include "llvm/CodeGen/AsmPrinter.h"
#include "llvm/CodeGen/MachineInstr.h"
#include "llvm/CodeGen/TargetOpcodes.h"
#include "llvm/MC/MCContext.h"
#include "llvm/MC/MCStreamer.h"

namespace sora {

namespace {

class TracePrinter : public llvm::AsmPrinterHandler {
public:
    explicit TracePrinter(llvm::AsmPrinter& printer) : printer_(printer), context_(printer.OutContext) {}

    void beginFunction(const llvm::MachineFunction*) override { functions_.push_back({printer_.CurrentFnSym, {}}); }

    void endFunction(const llvm::MachineFunction*) override {
        if (functions_.back().sites.empty()) functions_.pop_back();
    }

    void beginInstruction(const llvm::MachineInstr* instruction) override {
        bool isCall = instruction->getOpcode() == llvm::TargetOpcode::STATEPOINT;
        pending_ = isCall ? encoder_.encode(instruction->getDebugLoc().get()) : TraceEncoder::Position();
    }

    void endInstruction() override {
        if (!pending_.isKnown()) return;
        auto* label = context_.createTempSymbol();
        printer_.OutStreamer->emitLabel(label);
        functions_.back().sites.push_back({label, pending_});
        pending_ = {};
    }

    void endModule() override {
        if (functions_.empty()) return;
        auto& stream = *printer_.OutStreamer;
        stream.switchSection(dataSection(printer_, "traces"));
        stream.emitValueToAlignment(llvm::Align(4));
        stream.emitInt32(functions_.size());
        stream.emitInt32(encoder_.scopes().size());
        stream.emitInt32(encoder_.strings().size());
        stream.emitBinaryData(encoder_.scopes());
        stream.emitBinaryData(encoder_.strings());
        for (auto& function : functions_) emit(function, stream);
    }

private:
    struct Site {
        llvm::MCSymbol* label;
        TraceEncoder::Position position;
    };

    struct Function {
        llvm::MCSymbol* symbol;
        std::vector<Site> sites;
    };

    const llvm::MCExpr* distance(const llvm::MCSymbol* from, const llvm::MCSymbol* to) {
        return llvm::MCBinaryExpr::createSub(llvm::MCSymbolRefExpr::create(to, context_), llvm::MCSymbolRefExpr::create(from, context_), context_);
    }

    void emit(const Function& function, llvm::MCStreamer& stream) {
        auto* here = context_.createTempSymbol();
        auto* start = context_.createTempSymbol();
        auto* end = context_.createTempSymbol();
        stream.emitLabel(here);
        stream.emitValue(distance(here, function.symbol), 4);
        stream.emitULEB128Value(distance(start, end));
        stream.emitLabel(start);
        auto* previous = function.symbol;
        TraceEncoder::Position last;
        for (auto& site : function.sites) {
            stream.emitULEB128Value(distance(previous, site.label));
            auto lines = static_cast<int64_t>(site.position.line) - last.line;
            bool isMoved = site.position.scope != last.scope;
            stream.emitSLEB128IntValue(lines * 2 + isMoved);
            if (isMoved) stream.emitULEB128IntValue(site.position.scope);
            previous = site.label;
            last = site.position;
        }
        stream.emitLabel(end);
    }

    llvm::AsmPrinter& printer_;
    llvm::MCContext& context_;
    TraceEncoder encoder_;
    TraceEncoder::Position pending_;
    std::vector<Function> functions_;
};

}

std::unique_ptr<llvm::AsmPrinterHandler> createTracePrinter(llvm::AsmPrinter& printer) { return std::make_unique<TracePrinter>(printer); }

}
