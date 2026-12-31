// umbraLUT. Parts Copyright (C) 2026 EnglandLobster (Sony LUT Camera), the rest Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, see CREDITS.md and NOTICE.md.
// Other ways to write the app's fastest loop. All must give its bytes. Built for ARMv7 with VFP only.
// The copies with VLDM follow burst_in and burst_out in CalProbe/direct.h, which follow copyFromDevice and copyToDevice in
// native/uyvy.cpp of Sony LUT Camera, revision ebe1a81, https://github.com/EnglandLobster/sony-lut-camera, GPL-3.0.
#include "../../CalProbe/direct.h"
#include "bench.h"
#ifdef __arm__
ALWAYS uint32_t uxtab16(uint32_t a,uint32_t b){uint32_t r;__asm__("uxtab16 %0,%1,%2":"=r"(r):"r"(a),"r"(b));return r;}
// Two times the first step of blend(): colours from the average, Y0 from the first entry, Y1 from the second. Leaves the results in a and c.
// uadd8 sets the flags that sel reads, so both stay in one block. Nothing between them changes these flags.
ALWAYS void mix_two(uint32_t *a,uint32_t b,uint32_t *c,uint32_t d,uint32_t A,uint32_t B){
 uint32_t x=*a,y=*c,t;
 __asm__("uadd8 %[t],%[m],%[m]\n\t"
  "pkhbt %[t],%[x],%[b]\n\tqadd8 %[x],%[x],%[A]\n\tshadd8 %[x],%[x],%[b]\n\tsel %[x],%[x],%[t]\n\t"
  "pkhbt %[t],%[y],%[d]\n\tqadd8 %[y],%[y],%[B]\n\tshadd8 %[y],%[y],%[d]\n\tsel %[y],%[y],%[t]"
  :[x]"+&r"(x),[y]"+&r"(y),[t]"=&r"(t):[b]"r"(b),[d]"r"(d),[A]"r"(A),[B]"r"(B),[m]"r"(0x00ff00ffu):"cc");
 *a=x;*c=y;
}
#else
ALWAYS uint32_t uxtab16(uint32_t a,uint32_t b){return ((a+(b&0xff))&0xffff)|((a&0xffff0000u)+(b&0xff0000u));}
ALWAYS uint32_t mix_one(uint32_t a,uint32_t b,uint32_t r){uint32_t t=(a&0xffff)|(b&0xffff0000u);return (halve(addsat(a,r),b)&0x00ff00ffu)|(t&0xff00ff00u);}
ALWAYS void mix_two(uint32_t *a,uint32_t b,uint32_t *c,uint32_t d,uint32_t A,uint32_t B){*a=mix_one(*a,b,A);*c=mix_one(*c,d,B);}
#endif
static uint32_t ready[64][PATTERN];
HIDDEN void bench_pattern(void){for(int y=0;y<64;y++)for(int k=0;k<PATTERN;k++)ready[y][k]=strength(y,k&63,15);}
// Where the brightness list of a colour begins, and in i the places of Y0 and Y1 in it (bits 9 to 15 and 25 to 31).
ALWAYS const uint32_t *place(uint32_t w,uint32_t t,const uint32_t *map,const uint32_t *x,int how,uint32_t *i){
 uint32_t s=x[w&255]+x[256+((w>>16)&255)];
 if(how&SHORT){s=uxtab16(s,t);*i=bump(w,t);}else{s+=t&0x00ff00ffu;*i=bump(w,t&0xff00ff00u);}   // only bytes 1 and 3 of i are read
 return how&TILED?map+(((s<<5)&0x7c200)|((s>>13)&0x3d80)):map+(((s<<9)&0x7e000)|((s>>13)&0x1f80));
}
ALWAYS void ask(const uint32_t *m,uint32_t i){
 uint32_t a=(i>>9)&0x7f,b=i>>25;__builtin_prefetch(m+a);if((a^b)>>3)__builtin_prefetch(m+b);
}
ALWAYS void two(uint32_t *o,uint32_t w,const uint32_t *m,uint32_t i,uint32_t v,const uint32_t *n,uint32_t j,uint32_t A,uint32_t B,int how){
 uint32_t a=m[(i>>9)&0x7f],b=m[i>>25],c=n[(j>>9)&0x7f],d=n[j>>25];
 if(how&SHORT){
  uint32_t h=0x80808080u;__asm__("":"+r"(h));                         // else the compiler makes this number again for every use
  mix_two(&a,b,&c,d,A,B);o[0]=addsat(w^h,~a)^h;o[1]=addsat(v^h,~c)^h;
 }
 else{o[0]=blend(w,a,b,A);o[1]=blend(v,c,d,B);}
}
ALWAYS void two_now(uint32_t *o,const uint32_t *t,const uint32_t *map,const uint32_t *x,uint32_t A,uint32_t B,int how){
 uint32_t w=o[0],v=o[1],i,j;const uint32_t *m=place(w,t[0],map,x,how,&i),*n=place(v,t[1],map,x,how,&j);two(o,w,m,i,v,n,j,A,B,how);
}
ALWAYS void group(uint32_t *o,const uint32_t *t,const uint32_t *map,const uint32_t *x,uint32_t A,uint32_t B,int how,int many){
 const uint32_t *m[6];uint32_t i[6];
 for(int j=0;j<many;j++){m[j]=place(o[j],t[j],map,x,how,&i[j]);ask(m[j],i[j]);}
 for(int j=0;j<many;j+=2)two(o+j,o[j],m[j],i[j],o[j+1],m[j+1],i[j+1],A,B,how);
}
// An even number of pairs, from pair k of the photo's row on (even).
ALWAYS void try_row(uint32_t *p,int k,int words,const uint32_t *map,const uint32_t *t,int row,int how){
 uint32_t A=row&1?0x00010001u:0,B=A^0x00010001u;const uint32_t *x=map+524288;int end=k+words,many=2*(how&AHEAD);
 if(!many)for(;k+8<=end;k+=8,p+=8){const uint32_t *q=t+(k&63);two_now(p,q,map,x,A,B,how);two_now(p+2,q+2,map,x,A,B,how);two_now(p+4,q+4,map,x,A,B,how);two_now(p+6,q+6,map,x,A,B,how);}
 else for(;k+many<=end;k+=many,p+=many)group(p,t+(k&63),map,x,A,B,how,many);
 for(;k<end;k+=2,p+=2)two_now(p,t+(k&63),map,x,A,B,how);
}
typedef void (*Row)(uint32_t *p,int k,int words,const uint32_t *map,const uint32_t *t,int row);
#define TRY(n) __attribute__((noinline)) static void row_##n(uint32_t *p,int k,int words,const uint32_t *map,const uint32_t *t,int row){try_row(p,k,words,map,t,row,n);}
TRY(0) TRY(1) TRY(2) TRY(3) TRY(4) TRY(5) TRY(6) TRY(7) TRY(8) TRY(9) TRY(10) TRY(11) TRY(12) TRY(13) TRY(14) TRY(15)
static const Row ROWS[16]={row_0,row_1,row_2,row_3,row_4,row_5,row_6,row_7,row_8,row_9,row_10,row_11,row_12,row_13,row_14,row_15};
HIDDEN void bench_today(uint8_t *d,int stride,uint8_t *to,int tostride,int width,int rows,const uint32_t *map,int row,int kind,int todo,int way,int64_t *ns){
 rows_loop(d,stride,to,tostride,width,rows,map,row,kind,todo,way,ns);
}
HIDDEN void bench_look(const uint8_t *d,int stride,uint8_t *to,int tostride,int width,int rows,const uint32_t *map,int row,int kind,int how,int chunk){
 uint8_t space[WIDEST+64],*x=(uint8_t*)(((uintptr_t)space+63)&~(uintptr_t)63);uint32_t made[PATTERN];Row f=ROWS[how&15];
 for(int c=0;c<width;c+=chunk){
  int n=width-c<chunk?width-c:chunk;
  for(int y=0;y<rows;y++){
   move_in(x,d+c+(size_t)y*stride,n,1);
   if(!how)look_row((uint32_t*)x,n>>2,map,row+y,kind);                // begins the pattern anew, bench.c lets it have only columns that allow it
   else{
    const uint32_t *t=ready[(row+y)&63];
    if(!(how&READY)){for(int k=0;k<PATTERN;k++)made[k]=strength(row+y,k&63,15);t=made;}
    f((uint32_t*)x,c>>2,n>>2,map,t,row+y);
   }
   move_out(to+c+(size_t)y*tostride,x,n,1);
  }
 }
}
// ---- Copies. 0 memcpy, 1 LDM of 32 bytes, 2, 3, 4 VLDM of 32, 64 and 2 x 64 bytes ----
#ifdef __arm__
#define COPY(name,shift,body,...) static void name(uint8_t *d,const uint8_t *s,unsigned n){n>>=shift;if(!n)return;\
 __asm__ __volatile__("1:\n\tsubs %[n],%[n],#1\n\t" body "bne 1b\n\t":[s]"+r"(s),[d]"+r"(d),[n]"+r"(n)::__VA_ARGS__,"cc","memory");}
COPY(ldm32,5,"ldmia %[s]!,{r4,r5,r6,r8,r9,r10,r12,r14}\n\tstmia %[d]!,{r4,r5,r6,r8,r9,r10,r12,r14}\n\t","r4","r5","r6","r8","r9","r10","r12","r14")
COPY(vldm32,5,"vldmia %[s]!,{d0-d3}\n\tvstmia %[d]!,{d0-d3}\n\t","d0","d1","d2","d3")
#else
static void ldm32(uint8_t *d,const uint8_t *s,unsigned n){memcpy(d,s,n&~31u);}
#define vldm32 ldm32
#endif
static void piece(uint8_t *d,const uint8_t *s,unsigned n,int way){
 switch(way){case 1:ldm32(d,s,n);break;case 2:vldm32(d,s,n);break;case 3:burst_out(d,s,n);break;case 4:burst_in(d,s,n);break;default:memcpy(d,s,n);}
}
HIDDEN void bench_read(uint8_t *d,const uint8_t *s,unsigned n,int way){for(unsigned at=0;at<n;at+=PIECE)piece(d,s+at,n-at<PIECE?n-at:PIECE,way);}
HIDDEN void bench_write(uint8_t *d,const uint8_t *s,unsigned n,int way){for(unsigned at=0;at<n;at+=PIECE)piece(d+at,s,n-at<PIECE?n-at:PIECE,way);}
