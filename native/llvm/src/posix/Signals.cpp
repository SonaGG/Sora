#include <csignal>

extern "C" {

int sigaction(int, const struct sigaction*, struct sigaction* previous) {
    if (previous) *previous = {};
    return 0;
}

int sigaltstack(const stack_t*, stack_t*) { return -1; }

}
