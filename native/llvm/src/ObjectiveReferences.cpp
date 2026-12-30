#include "ObjectiveReferences.h"

#include "llvm/IR/Constants.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InstrTypes.h"
#include "llvm/Transforms/Utils/ModuleUtils.h"

namespace sora {

namespace {

constexpr char kSelectorPrefix[] = "sora.selector:";
constexpr char kClassPrefix[] = "sora.class:";
constexpr char kMessengerPrefix[] = "sora.messenger:";
constexpr char kNameSection[] = "__TEXT,__objc_methname,cstring_literals";
constexpr char kSelectorSection[] = "__DATA,__objc_selrefs,literal_pointers,no_dead_strip";
constexpr char kClassSection[] = "__DATA,__objc_classrefs,regular,no_dead_strip";
constexpr char kImageSection[] = "__DATA,__objc_imageinfo,regular,no_dead_strip";
constexpr char kProtocolPrefix[] = "_OBJC_PROTOCOL_$_";
constexpr char kProtocolSection[] = "__DATA,__objc_protolist,coalesced,no_dead_strip";
constexpr uint32_t kClassProperties = 64;

class ReferenceExpander {
public:
    explicit ReferenceExpander(llvm::Module& module) : module_(module), pointer_(llvm::PointerType::get(module.getContext(), 0)) {}

    void run() {
        bool found = false;
        for (auto& function : llvm::make_early_inc_range(module_)) {
            if (!function.isDeclaration()) continue;
            auto name = function.getName();
            if (name.consume_front(kMessengerPrefix)) {
                replace(function, *messenger(name));
                continue;
            }
            llvm::GlobalVariable* reference = nullptr;
            if (name.consume_front(kSelectorPrefix)) reference = selector(name);
            else if (name.consume_front(kClassPrefix)) reference = objectClass(name);
            if (!reference) continue;
            load(function, *reference);
            found = true;
        }
        if (registerProtocols() || found) describeImage();
    }

private:
    llvm::Function* messenger(llvm::StringRef name) {
        auto* type = llvm::FunctionType::get(pointer_, {pointer_, pointer_}, true);
        auto* function = llvm::cast<llvm::Function>(module_.getOrInsertFunction(name, type).getCallee());
        function->addFnAttr(llvm::Attribute::NonLazyBind);
        return function;
    }

    llvm::GlobalVariable* selector(llvm::StringRef name) {
        auto* text = llvm::ConstantDataArray::getString(module_.getContext(), name);
        auto* contents = new llvm::GlobalVariable(module_, text->getType(), true, llvm::GlobalValue::PrivateLinkage, text, "OBJC_METH_VAR_NAME_");
        contents->setSection(kNameSection);
        contents->setUnnamedAddr(llvm::GlobalValue::UnnamedAddr::Global);
        contents->setAlignment(llvm::Align(1));
        return reference(contents, "OBJC_SELECTOR_REFERENCES_", kSelectorSection);
    }

    llvm::GlobalVariable* objectClass(llvm::StringRef name) {
        auto* target = module_.getOrInsertGlobal(("OBJC_CLASS_$_" + name).str(), pointer_);
        return reference(target, "OBJC_CLASSLIST_REFERENCES_$_", kClassSection);
    }

    llvm::GlobalVariable* reference(llvm::Constant* target, const char* name, const char* section) {
        auto* result = new llvm::GlobalVariable(module_, pointer_, false, llvm::GlobalValue::InternalLinkage, target, name);
        result->setSection(section);
        result->setAlignment(llvm::Align(8));
        result->setExternallyInitialized(true);
        llvm::appendToCompilerUsed(module_, {result});
        return result;
    }

    bool registerProtocols() {
        llvm::SmallVector<llvm::GlobalVariable*> protocols;
        for (auto& global : module_.globals()) {
            if (global.hasInitializer() && global.getName().ltrim('\1').starts_with(kProtocolPrefix)) protocols.push_back(&global);
        }
        for (auto* protocol : protocols) reference(protocol, "OBJC_LABEL_PROTOCOL_$_", kProtocolSection);
        return !protocols.empty();
    }

    void replace(llvm::Function& function, llvm::Constant& value) {
        for (auto* user : llvm::make_early_inc_range(function.users())) {
            auto* call = llvm::cast<llvm::CallBase>(user);
            call->replaceAllUsesWith(&value);
            call->eraseFromParent();
        }
        function.eraseFromParent();
    }

    void load(llvm::Function& function, llvm::GlobalVariable& reference) {
        for (auto* user : llvm::make_early_inc_range(function.users())) {
            auto* call = llvm::cast<llvm::CallBase>(user);
            llvm::IRBuilder<> builder(call);
            auto* value = builder.CreateAlignedLoad(pointer_, &reference, llvm::Align(8));
            value->setMetadata(llvm::LLVMContext::MD_invariant_load, llvm::MDNode::get(module_.getContext(), {}));
            call->replaceAllUsesWith(value);
            call->eraseFromParent();
        }
        function.eraseFromParent();
    }

    void describeImage() {
        if (module_.getModuleFlag("Objective-C Version")) return;
        auto& context = module_.getContext();
        module_.addModuleFlag(llvm::Module::Error, "Objective-C Version", 2);
        module_.addModuleFlag(llvm::Module::Error, "Objective-C Image Info Version", uint32_t{0});
        module_.addModuleFlag(llvm::Module::Error, "Objective-C Image Info Section", llvm::MDString::get(context, kImageSection));
        auto* collection = llvm::ConstantInt::get(llvm::Type::getInt8Ty(context), 0);
        module_.addModuleFlag(llvm::Module::Error, "Objective-C Garbage Collection", collection);
        module_.addModuleFlag(llvm::Module::Error, "Objective-C Class Properties", kClassProperties);
    }

    llvm::Module& module_;
    llvm::PointerType* pointer_;
};

}

void expandObjectiveReferences(llvm::Module& module) {
    if (module.getTargetTriple().isOSBinFormatMachO()) ReferenceExpander(module).run();
}

}
