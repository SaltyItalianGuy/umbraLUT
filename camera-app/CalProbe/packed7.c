// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Built for ARMv7 only. Called only after the app has seen an ARMv7 processor.
#include "packed.h"
__attribute__((visibility("hidden"))) void packed_run7(uint32_t *p,int words,const uint32_t *map,int row){packed_loop(p,words,map,row);}
__attribute__((visibility("hidden"))) void kind_run7(uint32_t *p,int words,const uint32_t *map,int row,int kind){kind_loop(p,words,map,row,kind);}
#include "rawlook.h"
__attribute__((visibility("hidden"))) void raw_run7(uint32_t *p,int rows,const uint32_t *map,const uint8_t *dither,int row){raw_loop(p,rows,map,dither,row);}
__attribute__((visibility("hidden"))) void raw_dng7(uint32_t *p,int rows,const uint32_t *map,const uint8_t *dither,int row,uint8_t *out){raw_dng(p,rows,map,dither,row,out);}
