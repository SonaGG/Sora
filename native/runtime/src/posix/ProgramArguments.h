#pragma once

namespace sora {

struct ProgramArguments {
    int count;
    char** values;
};

extern ProgramArguments programArguments;

}
