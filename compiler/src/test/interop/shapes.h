#include <stdint.h>
#include <stdarg.h>
#include <stdbool.h>
#ifdef __cplusplus
extern "C" {
#endif
typedef struct { uint8_t r, g, b; } Color;
typedef struct { float x, y; } Vec2;
typedef struct { double x, y, z; } Vec3;
typedef struct { int8_t v; } Tiny;
typedef struct { int32_t id; const char* name; Vec2 at; int32_t data[3]; } Item;
typedef union { int32_t i; float f; uint8_t bytes[4]; } Bits;
typedef struct { long long a; double b; } Mixed;
typedef struct { double a; int32_t b; float c; } Reverse;
typedef struct { const char* text; int32_t length; } Slice;
typedef struct { float x, y, z; } Three;
typedef struct { long long a, b; } Wide;
typedef struct { int16_t a; char b[9]; } Bytes;
typedef struct __attribute__((packed)) { char a; double b; } Packed;
typedef union { double d; long long l; struct { float x, y; } v; } Any;
enum Mode { MODE_A = 1, MODE_B = 5, MODE_C = -3 };
enum class_like { FIRST, SECOND, THIRD };
typedef struct { unsigned a : 3; signed b : 5; unsigned c : 12; enum class_like k : 2; long long wide : 40; } Flags;
enum Loose { LOOSE_A = 4, LOOSE_B = 9 };
typedef struct Opaque Opaque;
typedef Vec2 (*Mapper)(Vec2, double);
typedef int (*Visitor)(void*, const char*, enum class_like);
typedef Mixed (*Combine)(Mixed, Wide, Vec3, int8_t, Three);
typedef Vec3 (*Turn)(Vec3, int16_t, Packed);
typedef int8_t (*Narrow)(int8_t, uint8_t, int16_t, bool);
typedef Slice (*Cut)(Slice, int);
typedef Three (*Lift)(Reverse, Any, Bytes);
extern int counter;
extern const char* title;
extern Vec2 origin;
extern int table[4];
#define LIMIT 77
#define LABEL "label text"
#define RATIO 1.5
Color mix(Color a, Color b);
Vec2 scale(Vec2 v, float s);
Vec3 cross(Vec3 a, Vec3 b);
Tiny tiny(Tiny t);
Item item(int32_t id, const char* name);
int32_t total(const Item* items, int count);
int32_t itemSum(Item value);
Bits bits(Bits b);
enum class_like next(enum class_like c);
enum Mode mode(int i);
int modeValue(enum Mode m);
void flags(Flags* f);
enum Loose loose(enum Loose value);
Opaque* openIt(int v);
int readIt(Opaque* o);
void closeIt(Opaque* o);
Vec2 apply(Mapper m, Vec2 v, double k);
int visitAll(Visitor v, void* data);
int sumAll(int count, ...);
double mixAll(const char* kinds, ...);
int many(int8_t a, int16_t b, int32_t c, int64_t d, float e, double f, uint8_t g, uint16_t h, bool i);
bool negate(bool b);
unsigned char high(void);
signed char low(void);
unsigned short word(void);
int constructed(void);
Mapper doubler(void);
Mixed swapped(Mixed m, Wide w);
Reverse reverse(Reverse r);
Slice slice(const char* text, int32_t length);
Three lift(Three t, float by);
Bytes shifted(Bytes b);
Packed packed(Packed p);
Any any(double d);
double crowded(int a, int b, int c, int d, int e, Wide w, int f, Mixed m);
double floats(Three a, Three b, Three c, Vec2 d, Three e, double f);
double sumMixed(int count, ...);
long long combined(Combine c);
double turned(Turn t, Vec3 v);
int narrowed(Narrow n);
int cut(Cut c, const char* text);
double lifted(Lift l);
Combine combiner(void);
Turn turner(void);
Narrow narrower(void);
#ifdef __cplusplus
}
#endif
