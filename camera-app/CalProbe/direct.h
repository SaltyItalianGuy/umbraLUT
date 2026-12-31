// umbraLUT. Parts Copyright (C) 2026 EnglandLobster (Sony LUT Camera), the rest Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, see CREDITS.md and NOTICE.md.
// The look straight in the memory of Sony's image chip, row by row.
// The burst copies follow copyFromDevice and copyToDevice in native/uyvy.cpp of Sony LUT Camera, revision ebe1a81,
// https://github.com/EnglandLobster/sony-lut-camera, GPL-3.0. Changed for Umbra 2026-12-28: C, whole blocks of 128 bytes only.
// The table prefetch and the table sorted by neighbouring colours are its ideas too, written new for Umbra's own table.
#include "packed.h"
#include "newsteps.h"
#include <string.h>
#if defined(__ARM_ARCH_7A__) && defined(__VFP_FP__) && !defined(__SOFTFP__)
// Both sides on 8 bytes, n a multiple of 128.
static void burst_in(uint8_t *d,const uint8_t *s,unsigned n){
 n>>=7;if(!n)return;
 __asm__ __volatile__("1:\n\tvldmia %[s]!,{d0-d7}\n\tvldmia %[s]!,{d8-d15}\n\tsubs %[n],%[n],#1\n\tvstmia %[d]!,{d0-d7}\n\tvstmia %[d]!,{d8-d15}\n\tbne 1b\n\t"
  :[s]"+r"(s),[d]"+r"(d),[n]"+r"(n)::"d0","d1","d2","d3","d4","d5","d6","d7","d8","d9","d10","d11","d12","d13","d14","d15","cc","memory");
}
static void burst_out(uint8_t *d,const uint8_t *s,unsigned n){
 n>>=6;if(!n)return;
 __asm__ __volatile__("1:\n\tvldmia %[s]!,{d0-d7}\n\tsubs %[n],%[n],#1\n\tvstmia %[d]!,{d0-d7}\n\tbne 1b\n\t"
  :[s]"+r"(s),[d]"+r"(d),[n]"+r"(n)::"d0","d1","d2","d3","d4","d5","d6","d7","cc","memory");
}
#else
static void burst_in(uint8_t *d,const uint8_t *s,unsigned n){memcpy(d,s,n&~127u);}
static void burst_out(uint8_t *d,const uint8_t *s,unsigned n){memcpy(d,s,n&~63u);}
#endif
static void move_in(uint8_t *d,const uint8_t *s,unsigned n,int fast){unsigned k=0;if(fast&&!(((uintptr_t)d|(uintptr_t)s)&7)){k=n&~127u;burst_in(d,s,k);}if(k<n)memcpy(d+k,s+k,n-k);}
static void move_out(uint8_t *d,const uint8_t *s,unsigned n,int fast){unsigned k=0;if(fast&&!(((uintptr_t)d|(uintptr_t)s)&7)){k=n&~63u;burst_out(d,s,k);}if(k<n)memcpy(d+k,s+k,n-k);}
// Where the brightness list of a colour begins. Kinds from 6 on:
// 6: 64 x 64 colours, 128 brightness steps. 7: 64 steps, neighbouring colours side by side. 8: 64 steps, table prefetch for 2 pairs.
// 9: kind 6 with it. 10: 64 steps, prefetch for 4 pairs. 11: kind 6 sorted like 7. 7, 8 and 10 must give the bytes of kind 0.
#define ALWAYS static inline __attribute__((always_inline))
ALWAYS int fine_y(int kind){return kind==6||kind==9||kind==11;}
ALWAYS int sorted(int kind){return kind==7||kind==11;}
ALWAYS const uint32_t *list_of(uint32_t i,const uint32_t *map,int kind){
 int s=fine_y(kind);
 if(sorted(kind))return map+((((i&0xf0)<<10)|((i&0x0c)<<6)|((i>>10)&0x3c00)|((i>>12)&0xc0))<<s);
 return map+((((i&0xfc)<<10)|((i>>12)&0xfc0))<<s);
}
ALWAYS uint32_t first_y(uint32_t i,int kind){return fine_y(kind)?(i>>9)&0x7f:(i>>10)&0x3f;}
ALWAYS uint32_t second_y(uint32_t i,int kind){return fine_y(kind)?i>>25:i>>26;}
ALWAYS uint32_t mix(uint32_t w,uint32_t a,uint32_t b,uint32_t r,int kind){
 uint32_t d=(halve(fine_y(kind)?addsat(a,r):a,b)&0x00ff00ffu)|(a&0x0000ff00u)|(b&0xff000000u);
 return addsat(w^0x80808080u,~d)^0x80808080u;
}
// One row of an even number of pairs.
ALWAYS void one_row(uint32_t *p,int words,const uint32_t *map,int row,int kind,int ahead){
 uint32_t fine[64];const uint32_t *t=DITHER[row&3];int mask=3;
 uint32_t A=row&1?0x00010001u:0,B=A^0x00010001u;
 if(fine_y(kind)){for(int k=0;k<64;k++){uint32_t x=IRREGULAR64[row&63][k];fine[k]=(x&0x00ff00ffu)|((x>>1)&0x01000100u);}t=fine;mask=63;}
 int k=0;
 for(;k+ahead<=words;k+=ahead){
  uint32_t i[4];const uint32_t *m[4];
  if(ahead>1)for(int j=0;j<ahead;j++){i[j]=bump(p[k+j],t[(k+j)&mask]);m[j]=list_of(i[j],map,kind)+first_y(i[j],kind);if(j)__builtin_prefetch(m[j],0);}
  for(int j=0;j<ahead;j++){
   uint32_t w=p[k+j],x,a,b;
   if(ahead>1){x=i[j];a=*m[j];b=*(m[j]-first_y(x,kind)+second_y(x,kind));}
   else{x=bump(w,t[k&mask]);const uint32_t *q=list_of(x,map,kind);a=q[first_y(x,kind)];b=q[second_y(x,kind)];}
   p[k+j]=mix(w,a,b,(k+j)&1?B:A,kind);
  }
 }
 for(;k<words;k++){uint32_t x=bump(p[k],t[k&mask]);const uint32_t *q=list_of(x,map,kind);p[k]=mix(p[k],q[first_y(x,kind)],q[second_y(x,kind)],k&1?B:A,kind);}
}
static void look_row(uint32_t *p,int words,const uint32_t *map,int row,int kind){
 switch(kind){
  case 6:one_row(p,words,map,row,6,1);break;
  case 7:one_row(p,words,map,row,7,1);break;
  case 8:one_row(p,words,map,row,8,2);break;
  case 9:one_row(p,words,map,row,9,2);break;
  case 10:one_row(p,words,map,row,10,4);break;
  case 11:one_row(p,words,map,row,11,1);break;
  case 12:step_row(p,words,map,row,12);break;
  case 13:step_row(p,words,map,row,13);break;
  case 14:step_row(p,words,map,row,14);break;
  case 15:step_row(p,words,map,row,15);break;
  case 16:step_row(p,words,map,row,16);break;
  case 17:step_row(p,words,map,row,17);break;
  case 18:step_row(p,words,map,row,18);break;
  default:kind_loop(p,words,map,row,kind);
 }
}
#include <time.h>
static inline int64_t nano(void){struct timespec t;clock_gettime(CLOCK_MONOTONIC,&t);return t.tv_sec*1000000000LL+t.tv_nsec;}
// do: 1 read, 2 look, 4 write. way: 0 in place, 1 one row at a time with the system's copy, 2 with bursts.
static void rows_loop(uint8_t *d,int stride,uint8_t *to,int tostride,int width,int rows,const uint32_t *map,int row,int kind,int todo,int way,int64_t *ns){
 uint8_t space[12288+64],*x=(uint8_t*)(((uintptr_t)space+63)&~(uintptr_t)63);
 memset(x,0,width);
 for(int y=0;y<rows;y++,d+=stride,to+=tostride){
  int64_t a=nano(),b,c;
  if(way==0){look_row((uint32_t*)d,width>>2,map,row+y,kind);ns[1]+=nano()-a;continue;}
  if(todo&1)move_in(x,d,width,way==2);b=nano();
  if(todo&2)look_row((uint32_t*)x,width>>2,map,row+y,kind);c=nano();
  if(todo&4)move_out(to,x,width,way==2);
  ns[0]+=b-a;ns[1]+=c-b;ns[2]+=nano()-c;
 }
}
