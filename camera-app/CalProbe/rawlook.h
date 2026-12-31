// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Applies a look inside Sony's compressed RAW, in place. Four 16-byte blocks at a time: 16 groups of red, green, green, blue.
// The table holds the change per group in 11 bit steps, for 64 x 128 x 64 steps of red, green and blue at any place: red<<21 | (green/2&0x3ff)<<11 | (blue&0x7ff).
#include <stdint.h>
#define RAW_W 6048
// Entries, red fastest, then green, then blue. Behind them three lists of 2048: where each value lies between the steps, in 1/32 steps.
#define RAW_MAP 524288
#define RAW_BYTES (RAW_MAP*4+3*2048*2)
// n: the places of the steps, 64, 128 and 64. 0 when they are not in order.
static int raw_lists(uint32_t *map,const uint16_t *n){
 uint16_t *o=(uint16_t*)(map+RAW_MAP);
 for(int c=0;c<3;c++,o+=2048){
  int m=c==1?128:64;for(int i=0;i<m;i++)if(n[i]>2047||(i&&n[i]<=n[i-1]))return 0;
  for(int x=0,i=0;x<2048;x++){while(i<m-1&&n[i+1]<=x)i++;if(x<=n[0])o[x]=0;else if(i==m-1)o[x]=32*i;else{int w=n[i+1]-n[i];o[x]=32*i+(64*(x-n[i])+w)/(2*w);}}
  n+=m;
 }
 return 1;
}
static inline __attribute__((always_inline)) void raw_open(const uint32_t *b,int16_t *v){
 uint32_t w=b[0];int mx=w&2047,mn=(w>>11)&2047,im=(w>>22)&15,ii=(w>>26)&15,d=mx-mn,s=(d>=128)+(d>=256)+(d>=512)+(d>=1024);
 // 14 values of 7 bits from bit 30 on. A 15th, 0, is for a block with the same place for its largest and smallest value.
 uint32_t a=(w>>30)|(b[1]<<2),c=(b[1]>>30)|(b[2]<<2),e=(b[2]>>30)|(b[3]<<2),f=b[3]>>30;
 uint32_t q[15]={a&127,(a>>7)&127,(a>>14)&127,(a>>21)&127,((a>>28)|(c<<4))&127,(c>>3)&127,(c>>10)&127,(c>>17)&127,(c>>24)&127,((c>>31)|(e<<1))&127,(e>>6)&127,(e>>13)&127,(e>>20)&127,((e>>27)|(f<<5))&127,0};
 const uint32_t *p=q;
 for(int i=0;i<16;i++){int x;if(i==im)x=mx;else if(i==ii)x=mn;else{x=((int)*p++<<s)+mn;if(x>2047)x=2047;}v[i]=x;}
}
static inline __attribute__((always_inline)) void raw_close(uint32_t *b,const int16_t *v){
 int mx=v[0],mn=v[0],im=0,ii=0;for(int i=1;i<16;i++){int x=v[i];if(x>mx){mx=x;im=i;}if(x<mn){mn=x;ii=i;}}
 if(im==ii)ii=(im+1)&15;
 int d=mx-mn,s=(d>=128)+(d>=256)+(d>=512)+(d>=1024),h=(1<<s)>>1;uint32_t o[4]={mx|mn<<11|im<<22|ii<<26,0,0,0};int k=0,at=30;uint32_t z=o[0];
 for(int i=0;i<16;i++){if(i==im||i==ii)continue;uint32_t q=(v[i]-mn+h)>>s;if(q>127)q=127;z|=q<<at;at+=7;if(at>=32){o[k++]=z;at-=32;z=at?q>>(7-at):0;}}
 b[0]=o[0];b[1]=o[1];b[2]=o[2];b[3]=o[3];
}
static inline int raw_cut(int x){return x<0?0:x>2047?2047:x;}
// rows: an even number of rows, from an even row. dither: 64 x 64 values of 0 to 31.
// out: null for Sony's compressed form in place. Otherwise the photo is left as it is, and out gets 11 bits per pixel without gaps,
// highest bit first, as a DNG holds them.
#define RAW_ROW 8316
static inline __attribute__((always_inline)) void raw_pack(uint32_t *o,const int16_t *a,const int16_t *b){
 uint32_t z=0;int n=0;
 for(int i=0;i<16;i++){uint32_t c=(uint32_t)a[i]<<11|(uint32_t)b[i];
  if(n<10){z=z<<22|c;n+=22;}else{int k=n-10;*o++=__builtin_bswap32(z<<(22-k)|c>>k);z=c&((1u<<k)-1);n=k;}}
}
static inline __attribute__((always_inline)) void raw_any(uint32_t *p,int rows,const uint32_t *map,const uint8_t *dither,int row,uint8_t *out){
 int16_t r[16],g[16],h[16],b[16];const uint16_t *at=(const uint16_t*)(map+RAW_MAP);
 for(int y=0;y<rows;y+=2,p+=RAW_W/2){
  uint32_t *t=p+RAW_W/4;const uint8_t *n=dither+(((row+y)>>1)&63)*64;
  for(int x=0;x<RAW_W/4;x+=8){
   __builtin_prefetch(p+x+32,1);__builtin_prefetch(t+x+32,1);
   raw_open(p+x,r);raw_open(p+x+4,g);raw_open(t+x,h);raw_open(t+x+4,b);
   const uint8_t *m=n+((x<<1)&63);
   for(int i=0;i<16;i+=2){                       // two neighbouring groups share a change: calmer in the dark, and half the lookups
    int k=m[i],R=at[(r[i]+r[i+1])>>1]+k,G=at[2048+((((g[i]+h[i])>>1)+((g[i+1]+h[i+1])>>1))>>1)]+k,B=at[4096+((b[i]+b[i+1])>>1)]+k;
    uint32_t d=map[(B>>5)<<13|(G>>5)<<6|R>>5];int dr=(int32_t)d>>21,dg=((int32_t)(d<<11)>>22)*2,db=(int32_t)(d<<21)>>21;
    for(int e=i;e<i+2;e++){r[e]=raw_cut(r[e]+dr);g[e]=raw_cut(g[e]+dg);h[e]=raw_cut(h[e]+dg);b[e]=raw_cut(b[e]+db);}
   }
   if(out){uint32_t *o=(uint32_t*)(out+(size_t)y*RAW_ROW+(x>>3)*44);raw_pack(o,r,g);raw_pack(o+RAW_ROW/4,h,b);continue;}
   raw_close(p+x,r);raw_close(p+x+4,g);raw_close(t+x,h);raw_close(t+x+4,b);
  }
 }
}
static void raw_loop(uint32_t *p,int rows,const uint32_t *map,const uint8_t *dither,int row){raw_any(p,rows,map,dither,row,0);}
static void raw_dng(uint32_t *p,int rows,const uint32_t *map,const uint8_t *dither,int row,uint8_t *out){raw_any(p,rows,map,dither,row,out);}
