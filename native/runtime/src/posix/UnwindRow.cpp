#include "UnwindRow.h"

#include "Platform.h"

namespace sora {

namespace {

constexpr uint8_t kOperandMask = 0x3F;
constexpr size_t kMaxRememberedRows = 4;

enum Instruction : uint8_t {
    kNop = 0x00,
    kSetLocation = 0x01,
    kAdvance1 = 0x02,
    kAdvance2 = 0x03,
    kAdvance4 = 0x04,
    kOffsetExtended = 0x05,
    kRestoreExtended = 0x06,
    kUndefinedRegister = 0x07,
    kSameValue = 0x08,
    kInRegister = 0x09,
    kRememberState = 0x0A,
    kRestoreState = 0x0B,
    kDefineFrame = 0x0C,
    kDefineFrameRegister = 0x0D,
    kDefineFrameOffset = 0x0E,
    kDefineFrameExpression = 0x0F,
    kExpression = 0x10,
    kOffsetExtendedSigned = 0x11,
    kDefineFrameSigned = 0x12,
    kDefineFrameOffsetSigned = 0x13,
    kValueOffset = 0x14,
    kValueExpression = 0x16,
    kNegateSignature = 0x2D,
    kArgumentsSize = 0x2E,
    kAdvance = 0x40,
    kOffset = 0x80,
    kRestore = 0xC0,
};

class RowBuilder {
public:
    RowBuilder(const CommonDescription& common, UnwindRow& row) : common_(common), row_(row), reader_(common.instructions) {}

    void run(const uint8_t* instructions, const uint8_t* end, uintptr_t location, uintptr_t address) {
        reader_ = ByteReader(instructions);
        while (reader_.cursor() < end) {
            auto code = reader_.take<uint8_t>();
            auto operand = static_cast<uint8_t>(code & kOperandMask);
            switch (code & ~kOperandMask) {
                case kAdvance: location += operand * common_.codeAlignment; break;
                case kOffset: set(operand, UnwindRow::kSaved, scaled(number())); break;
                case kRestore: restore(operand); break;
                default: location += execute(code, location); break;
            }
            if (location > address) return;
        }
    }

    void finishCommon() { initial_ = row_; }

private:
    [[gnu::noinline]] intptr_t number() { return static_cast<intptr_t>(reader_.next()); }

    [[gnu::noinline]] intptr_t signedNumber() { return reader_.nextSigned(); }

    intptr_t scaled(intptr_t factor) const { return factor * common_.dataAlignment; }

    [[gnu::noinline]] void set(uint64_t number, UnwindRow::Kind kind, intptr_t value) {
        auto index = registerIndex(number);
        if (index < kRegisterCount) row_.set(index, {kind, value});
    }

    void setExpression(UnwindRow::Kind kind) {
        auto index = number();
        set(index, kind, reinterpret_cast<intptr_t>(reader_.cursor()));
        reader_.skip(number());
    }

    void restore(uint64_t number) {
        auto index = registerIndex(number);
        if (index >= kRegisterCount) return;
        auto bit = 1u << index;
        row_.rules[index] = initial_.rules[index];
        row_.changed = (row_.changed & ~bit) | (initial_.changed & bit);
    }

    void defineFrame(uint64_t number) {
        row_.frameRegister = number;
        row_.frameExpression = nullptr;
    }

    uintptr_t execute(uint8_t code, uintptr_t location) {
        intptr_t index;
        switch (code) {
            case kNop:
            case kNegateSignature: break;
            case kSetLocation: return common_.pointers.read(reader_) - location;
            case kAdvance1: return reader_.take<uint8_t>() * common_.codeAlignment;
            case kAdvance2: return reader_.take<uint16_t>() * common_.codeAlignment;
            case kAdvance4: return reader_.take<uint32_t>() * common_.codeAlignment;
            case kOffsetExtended: index = number(); set(index, UnwindRow::kSaved, scaled(number())); break;
            case kOffsetExtendedSigned: index = number(); set(index, UnwindRow::kSaved, scaled(signedNumber())); break;
            case kRestoreExtended: restore(number()); break;
            case kUndefinedRegister: set(number(), UnwindRow::kUndefined, 0); break;
            case kSameValue: set(number(), UnwindRow::kUnchanged, 0); break;
            case kInRegister: index = number(); set(index, UnwindRow::kRegister, number()); break;
            case kRememberState: remember(); break;
            case kRestoreState: recall(); break;
            case kDefineFrame: defineFrame(number()); row_.frameOffset = number(); break;
            case kDefineFrameSigned: defineFrame(number()); row_.frameOffset = scaled(signedNumber()); break;
            case kDefineFrameRegister: row_.frameRegister = number(); break;
            case kDefineFrameOffset: row_.frameOffset = number(); break;
            case kDefineFrameOffsetSigned: row_.frameOffset = scaled(signedNumber()); break;
            case kDefineFrameExpression: row_.frameExpression = reader_.cursor(); reader_.skip(number()); break;
            case kExpression: setExpression(UnwindRow::kSavedAt); break;
            case kValueExpression: setExpression(UnwindRow::kValueAt); break;
            case kValueOffset: index = number(); set(index, UnwindRow::kValue, scaled(number())); break;
            case kArgumentsSize: row_.argumentsSize = number(); break;
            default: fail("unknown instruction in unwind data");
        }
        return 0;
    }

    void remember() {
        if (rememberedCount_ == kMaxRememberedRows) fail("unwind data remembers too many rows");
        remembered_[rememberedCount_++] = row_;
    }

    void recall() {
        if (!rememberedCount_) fail("unwind data recalls a missing row");
        auto argumentsSize = row_.argumentsSize;
        row_ = remembered_[--rememberedCount_];
        row_.argumentsSize = argumentsSize;
    }

    const CommonDescription& common_;
    UnwindRow& row_;
    ByteReader reader_;
    size_t rememberedCount_ = 0;
    UnwindRow initial_;
    UnwindRow remembered_[kMaxRememberedRows];
};

}

UnwindRow UnwindRow::at(const CommonDescription& common, const FrameDescription& description, uintptr_t address) {
    UnwindRow row;
    row.frameExpression = nullptr;
    row.argumentsSize = 0;
    row.changed = 0;
    RowBuilder builder(common, row);
    builder.run(common.instructions, common.end, 0, UINTPTR_MAX);
    builder.finishCommon();
    builder.run(description.instructions, description.end, description.function, address);
    return row;
}

}
