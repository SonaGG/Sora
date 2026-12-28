#include "shapes.h"
#include <stdlib.h>
#include <string.h>
struct Opaque { int v; };
static int made; struct Maker { int n; Maker() { n = 41; made = n + 1; } }; static Maker maker;
extern "C" {
int counter = 10; const char* title = "a title"; Vec2 origin = {1.5f, 2.5f}; int table[4] = {1, 2, 3, 4};
Color mix(Color a, Color b) { return {(uint8_t)((a.r+b.r)/2), (uint8_t)((a.g+b.g)/2), (uint8_t)((a.b+b.b)/2)}; }
Vec2 scale(Vec2 v, float s) { return {v.x*s, v.y*s}; }
Vec3 cross(Vec3 a, Vec3 b) { return {a.y*b.z-a.z*b.y, a.z*b.x-a.x*b.z, a.x*b.y-a.y*b.x}; }
Tiny tiny(Tiny t) { return {(int8_t)-t.v}; }
Item item(int32_t id, const char* name) { return {id, strdup(name), {0.5f, 0.25f}, {id, id*2, id*3}}; }
int32_t total(const Item* items, int count) { int s = 0; for (int i = 0; i < count; i++) s += items[i].id + items[i].data[2]; return s; }
int32_t itemSum(Item v) { return v.id + v.data[0] + v.data[1] + v.data[2] + (int)strlen(v.name); }
Bits bits(Bits b) { b.i ^= 0x80000000; return b; }
enum class_like next(enum class_like c) { return (enum class_like)((c + 1) % 3); }
enum Mode mode(int i) { return i == 0 ? MODE_A : i == 1 ? MODE_B : MODE_C; }
int modeValue(enum Mode m) { return m; }
void flags(Flags* f) { f->a++; f->b--; f->c *= 2; f->k = THIRD; f->wide = -f->wide; }
enum Loose loose(enum Loose v) { return v == LOOSE_A ? LOOSE_B : LOOSE_A; }
Opaque* openIt(int v) { return new Opaque{v}; }
int readIt(Opaque* o) { return o ? o->v : -1; }
void closeIt(Opaque* o) { delete o; }
Vec2 apply(Mapper m, Vec2 v, double k) { return m(v, k); }
int visitAll(Visitor v, void* data) { return v(data, "one", FIRST) + v(data, "two", SECOND) + v(data, 0, THIRD); }
int sumAll(int count, ...) { va_list l; va_start(l, count); int s = 0; while (count--) s += va_arg(l, int); va_end(l); return s; }
double mixAll(const char* k, ...) { va_list l; va_start(l, k); double s = 0; for (; *k; k++) switch (*k) {
 case 'i': s += va_arg(l, int); break; case 'l': s += va_arg(l, long long); break; case 'd': s += va_arg(l, double); break;
 case 's': s += strlen(va_arg(l, const char*)); break; case 'p': s += va_arg(l, void*) ? 1000 : 0; break; } va_end(l); return s; }
int many(int8_t a, int16_t b, int32_t c, int64_t d, float e, double f, uint8_t g, uint16_t h, bool i) { return a + b + c + (int)d + (int)e + (int)f + g + h + i; }
bool negate(bool b) { return !b; }
unsigned char high(void) { return 200; } signed char low(void) { return -100; } unsigned short word(void) { return 60000; }
int constructed(void) { return made; }
static Vec2 twice(Vec2 v, double k) { return {v.x*2, (float)(v.y*2+k)}; } Mapper doubler(void) { return twice; }
Mixed swapped(Mixed m, Wide w) { return {(long long)m.b + w.b, (double)(m.a + w.a)}; }
Reverse reverse(Reverse r) { return {r.b + 0.5, (int32_t)r.a, r.c * 2}; }
Slice slice(const char* text, int32_t length) { return {text + 1, length - 1}; }
Three lift(Three t, float by) { return {t.x + by, t.y + by, t.z + by}; }
Bytes shifted(Bytes b) { Bytes r = b; r.a = (int16_t)-b.a; for (int i = 0; i < 9; i++) r.b[i] = b.b[8 - i]; return r; }
Packed packed(Packed p) { return {(char)(p.a + 1), p.b * 2}; }
Any any(double d) { Any a; a.d = d; return a; }
double crowded(int a, int b, int c, int d, int e, Wide w, int f, Mixed m) { return a + b * 2 + c * 3 + d * 4 + e * 5 + w.a * 6 + w.b * 7 + f * 8 + m.a * 9 + m.b * 10; }
double floats(Three a, Three b, Three c, Vec2 d, Three e, double f) { return a.x + b.y * 2 + c.z * 3 + d.x * 4 + e.y * 5 + e.z * 6 + f * 7; }
double sumMixed(int count, ...) { va_list l; va_start(l, count); double s = 0; while (count--) { Mixed m = va_arg(l, Mixed); Vec3 v = va_arg(l, Vec3); s += m.a + m.b + v.x + v.y + v.z; } va_end(l); return s; }
long long combined(Combine c) { Mixed m = c({1, 2.5}, {3, 4}, {5, 6, 7}, -8, {9, 10, 11}); return m.a * 1000 + (long long)m.b; }
double turned(Turn t, Vec3 v) { Vec3 r = t(v, -3, {4, 0.5}); return r.x * 100 + r.y * 10 + r.z; }
int narrowed(Narrow n) { return n(-5, 250, -300, true); }
int cut(Cut c, const char* text) { Slice s = c({text, (int32_t)strlen(text)}, 2); return s.length * 1000 + s.text[0]; }
double lifted(Lift l) { Any a; a.v.x = 3; a.v.y = 4; Three t = l({1.5, 2, 2.5f}, a, {7, {1, 2, 3, 4, 5, 6, 7, 8, 9}}); return t.x * 100 + t.y * 10 + t.z; }
static Mixed combine(Mixed m, Wide w, Vec3 v, int8_t s, Three t) { return {m.a + w.b + s, m.b + v.z + t.z}; } Combine combiner(void) { return combine; }
static Vec3 turn(Vec3 v, int16_t s, Packed p) { return {v.y * s, v.z + p.a, v.x + p.b}; } Turn turner(void) { return turn; }
static int8_t narrow(int8_t a, uint8_t b, int16_t c, bool d) { return (int8_t)(a - (b > 200) - (c < 0) - d); } Narrow narrower(void) { return narrow; }
}
