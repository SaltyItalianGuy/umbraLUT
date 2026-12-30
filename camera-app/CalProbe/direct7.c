// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Built for ARMv7 with VFP only. Called only after the app has seen an ARMv7 processor.
#include "direct.h"
__attribute__((visibility("hidden"))) void direct_rows7(uint8_t *d,int stride,uint8_t *to,int tostride,int width,int rows,const uint32_t *map,int row,int kind,int todo,int way,int64_t *ns){rows_loop(d,stride,to,tostride,width,rows,map,row,kind,todo,way,ns);}
__attribute__((visibility("hidden"))) void direct_fetch7(uint8_t *d,const uint8_t *s,unsigned n){move_in(d,s,n,1);}
__attribute__((visibility("hidden"))) void look_row7(uint32_t *p,int words,const uint32_t *map,int row,int kind){look_row(p,words,map,row,kind);}
