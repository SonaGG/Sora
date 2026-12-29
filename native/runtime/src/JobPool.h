#pragma once

namespace sora {

class JobPool {
public:
    using Enter = void* (*)();
    using Leave = void (*)(void* token);

    JobPool() : token_(enter_ ? enter_() : nullptr) {}
    ~JobPool() {
        if (token_) leave_(token_);
    }
    JobPool(const JobPool&) = delete;
    JobPool& operator=(const JobPool&) = delete;

    static void use(Enter enter, Leave leave) {
        enter_ = enter;
        leave_ = leave;
    }

private:
    static inline Enter enter_;
    static inline Leave leave_;

    void* token_;
};

}
