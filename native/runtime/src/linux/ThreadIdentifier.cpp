#include <sys/syscall.h>
#include <unistd.h>

#include "Platform.h"

namespace sora {

uint64_t threadIdentifier() { return static_cast<uint64_t>(syscall(SYS_gettid)); }

}
