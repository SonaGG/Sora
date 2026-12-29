#pragma once

#include "ObjectiveApi.h"

namespace sora {

template <typename Result = id, typename... Arguments>
[[gnu::always_inline]] inline Result send(id receiver, SEL selector, Arguments... arguments) {
    return reinterpret_cast<Result (*)(id, SEL, Arguments...)>(objc_msgSend)(receiver, selector, arguments...);
}

template <typename Result = id, typename... Arguments>
[[gnu::always_inline]] inline Result sendSuper(id receiver, Class superclass, SEL selector, Arguments... arguments) {
    objc_super target{receiver, superclass};
    return reinterpret_cast<Result (*)(objc_super*, SEL, Arguments...)>(objc_msgSendSuper)(&target, selector, arguments...);
}

inline id asObject(Class cls) { return reinterpret_cast<id>(cls); }

}
