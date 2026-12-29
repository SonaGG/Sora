#pragma once

#include "Interruption.h"

extern "C" {

void sora_enter_callback(sora::Interruption* saved);
void sora_leave_callback(const sora::Interruption* saved);

}

namespace sora {

class Inside {
public:
    Inside() { sora_enter_callback(&saved_); }
    ~Inside() { sora_leave_callback(&saved_); }
    Inside(const Inside&) = delete;
    Inside& operator=(const Inside&) = delete;

private:
    Interruption saved_;
};

}
