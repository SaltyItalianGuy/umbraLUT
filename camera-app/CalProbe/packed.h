// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
#pragma once
// 64-step offset LUT, four channels per operation. Pixel pair in memory: U Y0 V Y1.
// Each table entry holds the inverted signed offsets as bytes [dU,dY,dV,dY].
#include <stdint.h>
#if defined(__ARM_ARCH_7A__)
static inline uint32_t halve(uint32_t a,uint32_t b){uint32_t r;__asm__("shadd8 %0,%1,%2":"=r"(r):"r"(a),"r"(b));return r;}
static inline uint32_t bump(uint32_t a,uint32_t b){uint32_t r;__asm__("uqadd8 %0,%1,%2":"=r"(r):"r"(a),"r"(b));return r;}
static inline uint32_t addsat(uint32_t a,uint32_t b){uint32_t r;__asm__("qadd8 %0,%1,%2":"=r"(r):"r"(a),"r"(b));return r;}
#else
static inline uint32_t halve(uint32_t a,uint32_t b){
 uint32_t r=0;for(int k=0;k<32;k+=8)r|=(uint32_t)(((((int8_t)(a>>k))+((int8_t)(b>>k)))>>1)&255)<<k;return r;}
static inline uint32_t bump(uint32_t a,uint32_t b){
 uint32_t r=0;for(int k=0;k<32;k+=8){uint32_t v=((a>>k)&255)+((b>>k)&255);r|=(v>255?255:v)<<k;}return r;}
static inline uint32_t addsat(uint32_t a,uint32_t b){
 uint32_t r=0;for(int k=0;k<32;k+=8){int v=(int8_t)(a>>k)+(int8_t)(b>>k);v=v<-128?-128:v>127?127:v;r|=(uint32_t)(v&255)<<k;}return r;}
#endif
// i is the pixel pair plus a 0 to 3 pattern. A value between two table entries therefore uses
// each one in proportion to how close it is, which hides the edges between entries.
static inline uint32_t packed_pair(uint32_t w,uint32_t t,const uint32_t *map){
 uint32_t i=bump(w,t);
 const uint32_t *m=map+(((i&0xfc)<<10)|((i>>12)&0xfc0));
 uint32_t a=m[(i>>10)&0x3f],b=m[i>>26];
 uint32_t d=(halve(a,b)&0x00ff00ffu)|(a&0x0000ff00u)|(b&0xff000000u);
 return addsat(w^0x80808080u,~d)^0x80808080u;
}
// 0 to 3 patterns in memory order dU,dY0,dV,dY1: four pixel pairs by four rows.
static const uint32_t DITHER[4][4]={
 {0x02030000u,0x02010003u,0x02030000u,0x02010003u},
 {0x01000302u,0x01020301u,0x01000302u,0x01020301u},
 {0x02030000u,0x02010003u,0x02030000u,0x02010003u},
 {0x01000302u,0x01020301u,0x01000302u,0x01020301u}};
#define ROW 3000
static inline void packed_loop(uint32_t *p,int words,const uint32_t *map,int row){
 for(;words>0;words-=ROW,row++){
  const uint32_t *t=DITHER[row&3];
  uint32_t A=t[0],B=t[1],C=t[2],D=t[3];
  int n=words<ROW?words:ROW;
  uint32_t *end=p+(n&~7),*stop=p+n;
  for(;p<end;p+=8){
   __builtin_prefetch(p+32,1);
   p[0]=packed_pair(p[0],A,map);p[1]=packed_pair(p[1],B,map);p[2]=packed_pair(p[2],C,map);p[3]=packed_pair(p[3],D,map);
   p[4]=packed_pair(p[4],A,map);p[5]=packed_pair(p[5],B,map);p[6]=packed_pair(p[6],C,map);p[7]=packed_pair(p[7],D,map);
  }
  for(int k=0;p<stop;p++,k++)*p=packed_pair(*p,t[k&3],map);
 }
}

// ---- Other ways to blend the same LUT, all with an irregular pattern ----
#include "irregular.h"
// r is 0 or 1 in both colour bytes. Halves are rounded up and down in turn, so the colour does not shift.
static inline uint32_t blend(uint32_t w,uint32_t a,uint32_t b,uint32_t r){
 uint32_t d=(halve(addsat(a,r),b)&0x00ff00ffu)|(a&0x0000ff00u)|(b&0xff000000u);
 return addsat(w^0x80808080u,~d)^0x80808080u;
}
// kind 1: 64 even steps. 2: 128 even steps. 3: curve and 64 even steps. 4: 64 uneven steps. 5: curve and 64 uneven steps.
// The 64-step kinds from 3 on have four lists of 256 behind the table: minus the curve, then the places of U, V and Y in 1/16 steps.
static inline __attribute__((always_inline)) uint32_t kind_pair(uint32_t w,uint32_t t,uint32_t r,const uint32_t *map,int kind){
 uint32_t a,b;const uint32_t *x=map+262144;
 if(kind>=4){
  uint32_t s=x[256+(w&255)]+x[512+((w>>16)&255)]+(t&0x00ff00ffu);
  const uint32_t *m=map+(((s<<8)&0x3f000)|((s>>14)&0xfc0));
  a=m[(x[768+((w>>8)&255)]+((t>>8)&255))>>4];b=m[(x[768+(w>>24)]+(t>>24))>>4];
 }else{
  uint32_t i=bump(w,t);
  if(kind==2){const uint32_t *m=map+(((i&0xfe)<<13)|((i>>10)&0x3f80));a=m[(i>>9)&0x7f];b=m[i>>25];}
  else{const uint32_t *m=map+(((i&0xfc)<<10)|((i>>12)&0xfc0));a=m[(i>>10)&0x3f];b=m[i>>26];}
 }
 if(kind==3||kind==5){a=addsat(a,x[(w>>8)&255]);b=addsat(b,x[w>>24]);}
 return blend(w,a,b,r);
}
static inline __attribute__((always_inline)) void mixed_loop(uint32_t *p,int words,const uint32_t *map,int row,int kind){
 for(;words>0;words-=ROW,row++){
  const uint32_t *t=kind>=4?IRREGULAR16[row&63]:kind==2?IRREGULAR128[row&63]:IRREGULAR64[row&63];
  uint32_t A=row&1?0x00010001u:0,B=A^0x00010001u;
  int n=words<ROW?words:ROW,k=0;
  uint32_t *end=p+(n&~7),*stop=p+n;
  for(;p<end;p+=8,k=(k+8)&63){
   const uint32_t *q=t+k;
   __builtin_prefetch(p+32,1);
   p[0]=kind_pair(p[0],q[0],A,map,kind);p[1]=kind_pair(p[1],q[1],B,map,kind);p[2]=kind_pair(p[2],q[2],A,map,kind);p[3]=kind_pair(p[3],q[3],B,map,kind);
   p[4]=kind_pair(p[4],q[4],A,map,kind);p[5]=kind_pair(p[5],q[5],B,map,kind);p[6]=kind_pair(p[6],q[6],A,map,kind);p[7]=kind_pair(p[7],q[7],B,map,kind);
  }
  for(;p<stop;p++,k++)*p=kind_pair(*p,t[k&63],k&1?B:A,map,kind);
 }
}
// Each kind gets its own copy of the loop, so no choice is made per pixel. 0 is the loop Umbra uses now.
static inline void kind_loop(uint32_t *p,int words,const uint32_t *map,int row,int kind){
 switch(kind){
  case 1:mixed_loop(p,words,map,row,1);break;
  case 2:mixed_loop(p,words,map,row,2);break;
  case 3:mixed_loop(p,words,map,row,3);break;
  case 4:mixed_loop(p,words,map,row,4);break;
  case 5:mixed_loop(p,words,map,row,5);break;
  default:packed_loop(p,words,map,row);
 }
}
