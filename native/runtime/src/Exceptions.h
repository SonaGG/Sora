#pragma once

extern "C" {

[[noreturn, gnu::weak, gnu::cold]] void sora_throw_array_index_out_of_bounds_exception();
[[noreturn, gnu::weak, gnu::cold]] void sora_throw_character_coding_exception();
[[noreturn, gnu::weak, gnu::cold]] void sora_throw_illegal_argument_exception();
[[noreturn, gnu::weak, gnu::cold]] void sora_throw_illegal_state_exception();
[[noreturn, gnu::weak, gnu::cold]] void sora_throw_index_out_of_bounds_exception();
[[noreturn, gnu::weak, gnu::cold]] void sora_throw_out_of_memory_error();

}
