#pragma once

#include "Object.h"

extern "C" {

[[gnu::weak]] sora::Object* sora_collection_size(sora::Object* collection, int32_t* result);
[[gnu::weak]] sora::Object* sora_collection_add(sora::Object* collection, sora::Object* element);
[[gnu::weak]] sora::Object* sora_collection_remove(sora::Object* collection, sora::Object* element);
[[gnu::weak]] sora::Object* sora_list_get(sora::Object* list, int32_t index, sora::Object** result);
[[gnu::weak]] sora::Object* sora_list_set(sora::Object* list, int32_t index, sora::Object* element);
[[gnu::weak]] sora::Object* sora_list_insert(sora::Object* list, int32_t index, sora::Object* element);
[[gnu::weak]] sora::Object* sora_list_remove(sora::Object* list, int32_t index);
[[gnu::weak]] sora::Object* sora_list_remove_last(sora::Object* list);
[[gnu::weak]] sora::Object* sora_iterator_has_next(sora::Object* iterator, bool* result);
[[gnu::weak]] sora::Object* sora_iterator_next(sora::Object* iterator, sora::Object** result);
[[gnu::weak]] sora::Object* sora_set_contains(sora::Object* set, sora::Object* element, bool* result);
[[gnu::weak]] sora::Object* sora_set_element(sora::Object* set, sora::Object* element, sora::Object** result);
[[gnu::weak]] sora::Object* sora_set_iterator(sora::Object* set, sora::Object** result);
[[gnu::weak]] sora::Object* sora_map_size(sora::Object* map, int32_t* result);
[[gnu::weak]] sora::Object* sora_map_contains_key(sora::Object* map, sora::Object* key, bool* result);
[[gnu::weak]] sora::Object* sora_map_get(sora::Object* map, sora::Object* key, sora::Object** result);
[[gnu::weak]] sora::Object* sora_map_key_iterator(sora::Object* map, sora::Object** result);
[[gnu::weak]] sora::Object* sora_map_set(sora::Object* map, sora::Object* key, sora::Object* value);
[[gnu::weak]] sora::Object* sora_map_remove(sora::Object* map, sora::Object* key);

}
