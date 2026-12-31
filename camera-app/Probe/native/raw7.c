// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// The look inside a RAW as the app does it, and with the places in the table asked for first. Built for ARMv7 only.
#include "../../CalProbe/rawlook.h"
#include "bench.h"
// As raw_any, but a block's 8 places are worked out and asked for before the first is read.
static void raw_ahead(uint32_t *p,int rows,const uint32_t *map,const uint8_t *dither,int row,uint8_t *out){
 int16_t r[16],g[16],h[16],b[16];const uint16_t *at=(const uint16_t*)(map+RAW_MAP);
 for(int y=0;y<rows;y+=2,p+=RAW_W/2){
  uint32_t *t=p+RAW_W/4;const uint8_t *n=dither+(((row+y)>>1)&63)*64;
  for(int x=0;x<RAW_W/4;x+=8){
   __builtin_prefetch(p+x+32,1);__builtin_prefetch(t+x+32,1);
   raw_open(p+x,r);raw_open(p+x+4,g);raw_open(t+x,h);raw_open(t+x+4,b);
   const uint8_t *m=n+((x<<1)&63);const uint32_t *w[8];
   for(int i=0;i<16;i+=2){
    int k=m[i],R=at[(r[i]+r[i+1])>>1]+k,G=at[2048+((((g[i]+h[i])>>1)+((g[i+1]+h[i+1])>>1))>>1)]+k,B=at[4096+((b[i]+b[i+1])>>1)]+k;
    w[i>>1]=map+((B>>5)<<13|(G>>5)<<6|R>>5);__builtin_prefetch(w[i>>1]);
   }
   for(int i=0;i<16;i+=2){
    uint32_t d=*w[i>>1];int dr=(int32_t)d>>21,dg=((int32_t)(d<<11)>>22)*2,db=(int32_t)(d<<21)>>21;
    for(int e=i;e<i+2;e++){r[e]=raw_cut(r[e]+dr);g[e]=raw_cut(g[e]+dg);h[e]=raw_cut(h[e]+dg);b[e]=raw_cut(b[e]+db);}
   }
   if(out){uint32_t *o=(uint32_t*)(out+(size_t)y*RAW_ROW+(x>>3)*44);raw_pack(o,r,g);raw_pack(o+RAW_ROW/4,h,b);continue;}
   raw_close(p+x,r);raw_close(p+x+4,g);raw_close(t+x,h);raw_close(t+x+4,b);
  }
 }
}
HIDDEN void bench_raw(uint32_t *p,int rows,const uint32_t *map,const uint8_t *dither,int row,uint8_t *out,int how){
 if(how)raw_ahead(p,rows,map,dither,row,out);else if(out)raw_dng(p,rows,map,dither,row,out);else raw_loop(p,rows,map,dither,row);
}
