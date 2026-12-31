// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// What bench.c (plain ARMv5) calls in bench7.c and raw7.c (ARMv7, with the flags of CalProbe's direct7.c and packed7.c).
#pragma once
#include <stdint.h>
#define HIDDEN __attribute__((visibility("hidden")))
// How a look is tried. 0 is the app's loop. The others add up:
#define AHEAD 3    // 1, 2, 3: work out the places of 2, 4 or 6 pairs first, and ask for them in the table
#define SHORT 4    // shorter arithmetic
#define TILED 8    // the table lies in page tiles, see tile in bench.c
#define READY 16   // the pattern comes from a list made once, not worked out for every row
#define WAYS 32
#define PATTERN 72 // 64 and the first 8 again, so that a group may begin anywhere
#define WIDEST 12288
HIDDEN void bench_pattern(void);
// The app's rows_loop, with its clock calls. to may be d.
HIDDEN void bench_today(uint8_t *d,int stride,uint8_t *to,int tostride,int width,int rows,const uint32_t *map,int row,int kind,int todo,int way,int64_t *ns);
// Columns of chunk bytes, all rows of one before the next. chunk>=width: whole rows.
HIDDEN void bench_look(const uint8_t *d,int stride,uint8_t *to,int tostride,int width,int rows,const uint32_t *map,int row,int kind,int how,int chunk);
// Copies in pieces: reading walks through s and always fills the same piece at d, writing the other way round. n: a multiple of 128.
#define COPIES 5
#define PIECE 12288
HIDDEN void bench_read(uint8_t *d,const uint8_t *s,unsigned n,int way);
HIDDEN void bench_write(uint8_t *d,const uint8_t *s,unsigned n,int way);
// raw_any of the app (how 0), or the same with the places of 8 lookups asked for first (how 1).
HIDDEN void bench_raw(uint32_t *p,int rows,const uint32_t *map,const uint8_t *dither,int row,uint8_t *out,int how);
