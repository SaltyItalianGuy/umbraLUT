// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// PC test for raw_open in ../../CalProbe/rawlook.h: a block with the same place for its largest and smallest value takes 15 values, not 14.
// The stack is filled with large numbers first, so a value read behind the 14 stored ones can't look right by chance.
#include <stdio.h>
#include <string.h>
#include "../../CalProbe/rawlook.h"
static uint32_t seed=1;static uint32_t rnd(void){seed^=seed<<13;seed^=seed>>17;return seed^=seed<<5;}
__attribute__((noinline)) static void open_one(const uint32_t *b,int16_t *v){raw_open(b,v);}
__attribute__((noinline)) static uint32_t dirty(uint32_t x){volatile uint32_t s[1024];for(int i=0;i<1024;i++)s[i]=x;return s[x&1023];}
// The block read bit by bit, the slow and plain way. A place behind the 14 stored values counts as 0.
static void plain(const uint32_t *b,int16_t *v){
 int f[18]={0},at=0;static const int bits[4]={11,11,4,4};
 for(int i=0;i<18;i++){int n=i<4?bits[i]:7;for(int k=0;k<n;k++,at++)f[i]|=(int)(b[at>>5]>>(at&31)&1)<<k;}
 int d=f[0]-f[1],s=0,k=4;while(s<4&&d>=128<<s)s++;
 for(int i=0;i<16;i++){int x=i==f[2]?f[0]:i==f[3]?f[1]:(k<18?f[k]<<s:0)+f[1];if(i!=f[2]&&i!=f[3])k++;v[i]=x>2047?2047:x;}
}
int main(void){
 uint32_t b[4];int16_t v[16],p[16],c[16];int bad=0;
 for(int n=0;n<2000000;n++){
  for(int i=0;i<4;i++)b[i]=rnd();
  if(n&1)b[0]=(b[0]&~(15u<<26))|((b[0]>>22)&15)<<26;                 // the same place twice
  if(n%5==0)b[0]=(b[0]&~(2047u<<11))|(b[0]&2047)<<11;                // and the same value
  dirty(rnd()|0x80000000u);open_one(b,v);plain(b,p);if(memcmp(v,p,sizeof v))bad++;
  for(int i=0;i<16;i++)if(v[i]<0||v[i]>2047)bad++;
 }
 for(int n=0;n<300000;n++){                                           // what raw_close writes comes back, exactly while the range is small
  int lo=rnd()%1900;for(int i=0;i<16;i++)v[i]=lo+(n%3?rnd()%128:0);
  raw_close(b,v);if(((b[0]>>22)&15)==((b[0]>>26)&15))bad++;open_one(b,c);if(memcmp(v,c,sizeof v))bad++;
 }
 printf(bad?"RAW blocks: %d wrong\n":"RAW blocks: right\n",bad);return bad!=0;
}
