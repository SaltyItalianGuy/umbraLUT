// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Benchmarks for the probe app, without a photo. src/Bench.java says what each call does. This file holds the checks, the made-up
// pictures and the plain ARMv5 reference. Only room() takes memory.
#include <jni.h>
#include <stdlib.h>
#include "../../CalProbe/direct.h"
#include "../../CalProbe/rawlook.h"
#include "../../CalProbe/rawnoise.h"
#include "bench.h"
#define CALL(type,name) JNIEXPORT type JNICALL Java_cam_umbra_intercept_Bench_##name
// The same numbers as in Bench.java.
enum {ADDRESS=-1,SIZE=-2,CHOICE=-3,UNCHECKED=-4,DIFFERENT=-5,PROCESSOR=-6,OVERLAP=-7};
#define AT(p) ((uint8_t*)(intptr_t)(p))
static int bad(jlong p,jint size,jlong need,int to){return !p||(p&(to-1))?ADDRESS:need<=0||need>size?SIZE:0;}
static int apart(jlong a,jlong n,jlong b,jlong m){return a+n<=b||b+m<=a;}
static uint32_t next(uint32_t *s){uint32_t x=*s;x^=x<<13;x^=x>>17;return *s=x^x<<5;}
// ---- Processor, clock, memory ----
#ifdef __arm__
#include <fcntl.h>
#include <unistd.h>
#include <sys/syscall.h>
static int seen(void){
 static int known=-1;if(known>=0)return known;
 char s[2048];int n=0,k,f=open("/proc/cpuinfo",O_RDONLY);if(f<0)return 0;
 while(n<(int)sizeof s-1&&(k=read(f,s+n,sizeof s-1-n))>0)n+=k;
 close(f);s[n]=0;
 char *a=strstr(s,"CPU architecture"),*v=strstr(s,"Features");if(a)a=strchr(a,':');
 if(a)do a++;while(*a==' '||*a=='\t');
 if(v){char *e=strchr(v,'\n');if(e)*e=0;}
 return known=a&&(*a=='7'||*a=='8')&&v&&strstr(v," vfp");
}
CALL(jint,cpu)(JNIEnv *e,jclass t){unsigned c=0;return syscall(345,&c,0,0)<0?-1:(jint)c;}
CALL(jint,cores)(JNIEnv *e,jclass t,jint mask){
 unsigned long m[4]={(unsigned long)mask,0,0,0};if(mask)syscall(241,0,4,m);
 m[0]=0;return syscall(242,0,sizeof m,m)<0?-1:(jint)m[0];
}
#else
static int seen(void){return 1;}
CALL(jint,cpu)(JNIEnv *e,jclass t){return 0;}
CALL(jint,cores)(JNIEnv *e,jclass t,jint mask){return 1;}
#endif
CALL(jboolean,able)(JNIEnv *e,jclass t){return seen()?JNI_TRUE:JNI_FALSE;}
CALL(void,empty)(JNIEnv *e,jclass t){}
CALL(jlong,clocks)(JNIEnv *e,jclass t,jint n){
 if(n<1||n>200000)return CHOICE;
 int64_t a=nano(),b=a;for(int i=0;i<n;i++)b=nano();return b-a;
}
CALL(jlong,room)(JNIEnv *e,jclass t,jint bytes){return bytes>0&&bytes<=8<<20?(jlong)(intptr_t)malloc(bytes):0;}
CALL(jint,touch)(JNIEnv *e,jclass t,jlong p,jint size,jint at,jint bytes){
 if(at<0||bytes<1||bytes>1<<20)return CHOICE;
 int r=bad(p,size,at+(jlong)bytes,1);if(r)return r;
 volatile uint8_t *d=AT(p);for(int i=0;i<bytes;i+=4096)d[at+i]=0;
 d[at+bytes-1]=0;return 0;
}
CALL(void,drop)(JNIEnv *e,jclass t,jlong p){free(AT(p));}
CALL(jlong,data)(JNIEnv *e,jclass t,jlong open,jint bytes){
 const struct {uint8_t *data;unsigned size;} *o=(void*)(intptr_t)open;       // how Open in CalProbe/direct.c begins
 return !o?ADDRESS:o->size!=(unsigned)bytes?SIZE:(jlong)(intptr_t)o->data;
}
CALL(jlong,sum)(JNIEnv *e,jclass t,jlong p,jint size,jint at,jint bytes){
 if(at<0||at&3||bytes<4||bytes&3||bytes>4<<20)return CHOICE;
 int r=bad(p,size,at+(jlong)bytes,4);if(r)return r;
 const uint32_t *x=(const uint32_t*)(AT(p)+at);uint32_t a=1,b=0;for(int i=0;i<bytes>>2;i++){a=(a^x[i])*16777619u;b+=a;}
 return ((uint64_t)a<<32|b)>>1;
}
// ---- N2 ----
CALL(jlong,chase)(JNIEnv *e,jclass t,jlong p,jint size,jint span,jint step,jint steps){
 if(step<32||step&3||span>4<<20||span/step<2||steps<1||steps>2000000)return CHOICE;
 int r=bad(p,size,span,4);if(r)return r;
 uint8_t *d=AT(p);uint32_t n=span/step,s=99;
 #define NODE(i) (*(uint32_t*)(d+(i)*(size_t)step))
 for(uint32_t i=0;i<n;i++)NODE(i)=i*step;
 for(uint32_t i=n-1;i;i--){uint32_t j=next(&s)%i,x=NODE(i);NODE(i)=NODE(j);NODE(j)=x;}      // one ring through all places
 uint32_t at=0;for(uint32_t i=0;i<n;i++){at=*(uint32_t*)(d+at);if(!at&&i<n-1)return DIFFERENT;}      // once around to fill the caches
 if(at)return DIFFERENT;
 int64_t a=nano();for(int i=0;i<steps;i++)at=*(uint32_t*)(d+at);
 a=nano()-a;*(volatile uint32_t*)d=at;return a;
}
// ---- Made-up looks and photos ----
// The places of Umbra Lab's steps for U and V, PLACES in desktop/engine.js.
static const uint8_t STEPS[128]={
 0,7,14,20,27,34,41,47,54,60,66,72,77,81,85,89,92,95,98,101,104,107,109,112,114,116,118,120,122,124,126,128,
 130,132,134,136,138,140,142,144,147,150,152,155,158,162,165,168,171,175,180,184,189,195,200,206,211,216,221,226,232,237,243,249,
 0,7,13,20,26,33,39,46,53,60,67,73,79,85,90,95,100,104,108,111,113,116,118,120,121,123,125,126,128,129,131,132,
 134,135,137,139,141,143,145,147,149,152,155,157,160,163,166,170,173,177,181,186,191,196,201,206,212,217,222,227,232,238,243,250};
// Four bytes of 0, 127, 128 or 255 each.
static uint32_t edge(uint32_t *s){uint32_t x=next(s);return (x&0x80808080u)|((x>>3)&0x01010101u)*127;}
static uint32_t wild(uint32_t *s){return next(s)&7?next(s):edge(s);}
CALL(jint,table)(JNIEnv *e,jclass t,jlong p,jint size,jint style,jint seed){
 if(style<0||style>2||!seed)return CHOICE;
 int r=bad(p,size,LOOK_WORDS*4,4);if(r)return r;
 uint32_t *o=(uint32_t*)AT(p),s=seed;
 for(int u=0;u<64;u++)for(int v=0;v<64;v++)for(int y=0;y<128;y++){
  uint32_t a=~((32-u)/3)&255,b=~((y-64)/6)&255,c=~((v-32)/4)&255;*o++=style==0?a|b<<8|c<<16|b<<24:style==1?next(&s):edge(&s);
 }
 uint8_t n[256];memcpy(n,STEPS,128);for(int i=0;i<128;i++)n[128+i]=2*i;
 return look_lists((uint32_t*)AT(p),n)==15?0:DIFFERENT;
}
// U5 to U1 at bits 18 to 14 of the place, V5 to V2 at 13 to 10, U0 at 9, V1 and V0 at 8 and 7, Y below: 2 x 4 neighbouring colours share a page.
// The lists get ones in the gaps between the parts, so that the carry from the pattern runs through.
CALL(jint,tile)(JNIEnv *e,jclass t,jlong from,jint size,jlong to,jint tosize){
 int r=bad(from,size,LOOK_WORDS*4,4);if(!r)r=bad(to,tosize,LOOK_WORDS*4,4);
 if(r)return r;
 if(!apart(from,LOOK_WORDS*4,to,LOOK_WORDS*4))return OVERLAP;
 const uint32_t *a=(const uint32_t*)AT(from);uint32_t *b=(uint32_t*)AT(to);
 for(int u=0;u<64;u++)for(int v=0;v<64;v++)memcpy(b+((u>>1)<<14|(v>>2)<<10|(u&1)<<9|(v&3)<<7),a+((u*64+v)<<7),512);
 a+=524288;b+=524288;
 for(int c=0;c<256;c++){uint32_t u=a[c],v=a[256+c]>>16;b[c]=(u&31)|0x1e0|(u>>5)<<9;b[256+c]=((v&63)|0x40|(v>>6)<<7)<<16;b[512+c]=a[512+c];}
 return 0;
}
static int beside(int x,int by,uint32_t *s){x+=(int)(next(s)%(2*by+1))-by;return x<0?0:x>255?255:x;}
CALL(jint,strip)(JNIEnv *e,jclass t,jlong p,jint size,jint width,jint rows,jint style,jint seed){
 if(width<8||width>WIDEST||width&7||rows<1||rows>256||style<0||style>3||!seed)return CHOICE;
 int r=bad(p,size,(jlong)width*rows,4);if(r)return r;
 uint32_t s=seed,*o=(uint32_t*)AT(p);int m=width>>2;
 for(int y=0;y<rows;y++){int U=100+y/8,V=150-y/8,Y=128;for(int x=0;x<m;x++){
  if(style==3){*o++=next(&s);continue;}
  uint32_t u,v,a,b;
  if(style==2){u=U=beside(U,6,&s);v=V=beside(V,6,&s);a=Y=beside(Y,12,&s);b=beside(Y,12,&s);}
  else{
   u=100+y/8+40*x/m;v=150-y/8-40*x/m;a=b=30+190*x/m+y/16;
   if(style==1){int k=(x/90+y/40)&3;u=beside(u+9*k,2,&s);v=beside(v-7*k,2,&s);a=beside(a/2+30*k,4,&s);b=beside(a,4,&s);}
  }
  *o++=u|a<<8|v<<16|b<<24;
 }}
 return 0;
}
// ---- N4 to N7, D5 ----
static uint16_t passed[WAYS][WIDEST/8+1];                                    // the widest rows that were right, or WRONG once, which stays
enum {WRONG=0xffff};
static int column(int width,int how,int chunk){return how>=0&&how<WAYS&&chunk>=64&&chunk<=WIDEST&&!(chunk&7)&&(how||!(chunk&255)||chunk>=width);}
CALL(jint,check)(JNIEnv *e,jclass t,jlong table,jint tablesize,jlong tiled,jint tiledsize,jlong work,jint worksize,jint width,jint how,jint chunk,jint seed){
 if(!seen())return PROCESSOR;
 if(width<8||width>WIDEST||width&7||!column(width,how,chunk)||!seed)return CHOICE;
 int line=width+24,n=8*line,r=bad(table,tablesize,LOOK_WORDS*4,4);if(!r)r=bad(work,worksize,3*n,8);
 if(!r&&how&TILED)r=bad(tiled,tiledsize,LOOK_WORDS*4,4);
 if(r)return r;
 if(!apart(work,3*n,table,LOOK_WORDS*4)||(how&TILED&&!apart(work,3*n,tiled,LOOK_WORDS*4)))return OVERLAP;
 const uint32_t *m=(const uint32_t*)AT(table),*q=how&TILED?(const uint32_t*)AT(tiled):m;uint8_t *src=AT(work),*a=src+n,*b=a+n;uint32_t s=seed;int64_t ns[3]={0,0,0};
 bench_pattern();
 for(int row=0;row<64&&!r;row+=8){
  for(int i=0;i<n;i+=4)*(uint32_t*)(src+i)=wild(&s);
  memset(a,0xa5,n);memset(b,0xa5,n);
  for(int y=0;y<8;y++){memcpy(a+y*line,src+y*line,width);look_row((uint32_t*)(a+y*line),width>>2,m,row+y,15);}      // plain code, as Direct.fast compares with
  if(!how&&chunk>=width)bench_today(src,line,b,line,width,8,m,row,15,7,2,ns);else bench_look(src,line,b,line,width,8,q,row,15,how,chunk);
  if(memcmp(a,b,n))r=DIFFERENT;                                              // also when a gap between rows was written
  bench_look(src,line,src,line,width,8,q,row,15,how,chunk);
  for(int y=0;y<8;y++)if(memcmp(a+y*line,src+y*line,width))r=DIFFERENT;
 }
 uint16_t *k=&passed[how][chunk/8];if(r)*k=WRONG;else if(*k<width)*k=width;          // narrow rows never reach the fast part of a loop
 return r;
}
static int fits(jlong p,jint size,jint at,jint stride,int width,int rows){
 if(at<0||at&7||stride<width||stride&7||width<8||width>WIDEST||width&7||rows<1||rows>256)return CHOICE;
 return bad(p,size,at+(jlong)(rows-1)*stride+width,8);
}
CALL(jlong,look)(JNIEnv *e,jclass t,jlong from,jint fromsize,jint at,jint stride,jlong to,jint tosize,jint out,jint outstride,jint width,jint rows,jlong table,jint tablesize,jint row,jint how,jint chunk){
 if(!seen())return PROCESSOR;
 if(row<0||row>65535||(chunk?!column(width,how,chunk):how))return CHOICE;
 int r=fits(from,fromsize,at,stride,width,rows);if(!r)r=fits(to,tosize,out,outstride,width,rows);
 if(!r)r=bad(table,tablesize,LOOK_WORDS*4,4);
 if(r)return r;
 if(!(from+at==to+out&&stride==outstride)&&!apart(from+at,(jlong)(rows-1)*stride+width,to+out,(jlong)(rows-1)*outstride+width))return OVERLAP;
 if(!apart(to+out,(jlong)(rows-1)*outstride+width,table,LOOK_WORDS*4))return OVERLAP;
 int right=passed[how][(chunk?chunk:WIDEST)/8];if(right==WRONG||right<width)return UNCHECKED;
 const uint32_t *m=(const uint32_t*)AT(table);int64_t ns[3]={0,0,0},a=nano();
 if(chunk)bench_look(AT(from)+at,stride,AT(to)+out,outstride,width,rows,m,row,15,how,chunk);
 else bench_today(AT(from)+at,stride,AT(to)+out,outstride,width,rows,m,row,15,7,2,ns);
 return nano()-a;
}
// ---- N9 ----
static uint8_t rawpassed[2];
CALL(jint,rawTable)(JNIEnv *e,jclass t,jlong p,jint size,jint style,jint seed){
 if(style<0||style>1||!seed)return CHOICE;
 int r=bad(p,size,RAW_BYTES,4);if(r)return r;
 uint32_t *o=(uint32_t*)AT(p),s=seed;uint16_t n[256];
 for(int b=0;b<64;b++)for(int g=0;g<128;g++)for(int x=0;x<64;x++)*o++=style?next(&s):(uint32_t)(20-x)<<21|(uint32_t)((g/2-32)&0x3ff)<<11|(uint32_t)((b-30)&0x7ff);
 for(int i=0;i<256;i++){int c=i<64?i:i<192?i-64:i-192,m=i>=64&&i<192?128:64;n[i]=256+c*c*1600/(m*m)+c;}
 return raw_lists((uint32_t*)AT(p),n)?0:DIFFERENT;
}
// 0 smooth, 1 noisy, 2 any bytes at all, and in every second block the same place for the largest and the smallest value.
static void rawfill(uint32_t *o,int rows,int style,uint32_t *s){
 for(int y=0;y<rows;y++)for(int x=0;x<RAW_W/16;x++,o+=4){
  if(style==2){for(int i=0;i<4;i++)o[i]=next(s);if(x&1)o[0]=(o[0]&~(15u<<26))|((o[0]>>22)&15)<<26;continue;}
  int16_t v[16];int m=300+4*x+y%64+((x&1)?200:0);for(int i=0;i<16;i++)v[i]=raw_cut(m+(style?(int)(next(s)%201)-100:i>>2));
  raw_close(o,v);
 }
}
CALL(jint,rawStrip)(JNIEnv *e,jclass t,jlong p,jint size,jint rows,jint style,jint seed){
 if(rows<2||rows>256||rows&1||style<0||style>2||!seed)return CHOICE;
 int r=bad(p,size,rows*RAW_W,4);if(r)return r;
 uint32_t s=seed;rawfill((uint32_t*)AT(p),rows,style,&s);return 0;
}
CALL(jint,rawCheck)(JNIEnv *e,jclass t,jlong table,jint tablesize,jlong work,jint worksize,jint how,jint seed){
 if(!seen())return PROCESSOR;
 if(how<0||how>1||!seed)return CHOICE;
 int n=8*RAW_W,k=8*RAW_ROW,r=bad(table,tablesize,RAW_BYTES,4);if(!r)r=bad(work,worksize,2*(n+k),4);
 if(r)return r;
 const uint32_t *m=(const uint32_t*)AT(table);uint8_t *a=AT(work),*b=a+n,*c=b+n,*d=c+k;uint32_t s=seed;
 for(int row=0;row<128&&!r;row+=8){
  rawfill((uint32_t*)a,8,(row>>3)%3,&s);memcpy(b,a,n);memset(c,0,k);memset(d,1,k);
  raw_dng((uint32_t*)a,8,m,RAWNOISE,row,c);bench_raw((uint32_t*)b,8,m,RAWNOISE,row,d,how);if(memcmp(c,d,k)||memcmp(a,b,n))r=DIFFERENT;
  raw_loop((uint32_t*)a,8,m,RAWNOISE,row);bench_raw((uint32_t*)b,8,m,RAWNOISE,row,0,how);if(memcmp(a,b,n))r=DIFFERENT;
 }
 if(r)rawpassed[how]=2;else if(!rawpassed[how])rawpassed[how]=1;
 return r;
}
CALL(jlong,raw)(JNIEnv *e,jclass t,jlong p,jint size,jlong table,jint tablesize,jlong out,jint outsize,jint row,jint rows,jint how){
 if(!seen())return PROCESSOR;
 if(how<0||how>1||rows<2||rows>256||rows&1||row<0||row>65534||row&1)return CHOICE;
 int r=bad(p,size,rows*RAW_W,4);if(!r)r=bad(table,tablesize,RAW_BYTES,4);
 if(!r&&out)r=bad(out,outsize,rows*RAW_ROW,4);
 if(r)return r;
 if(out&&!apart(p,rows*RAW_W,out,rows*RAW_ROW))return OVERLAP;
 if(!apart(out?out:p,rows*(out?RAW_ROW:RAW_W),table,RAW_BYTES))return OVERLAP;
 if(rawpassed[how]!=1)return UNCHECKED;
 int64_t a=nano();bench_raw((uint32_t*)AT(p),rows,(const uint32_t*)AT(table),RAWNOISE,row,out?AT(out):0,how);return nano()-a;
}
// ---- D1 to D4 ----
static uint8_t copypassed[COPIES];
CALL(jint,copyCheck)(JNIEnv *e,jclass t,jlong work,jint worksize,jint way,jint seed){
 if(!seen())return PROCESSOR;
 if(way<0||way>=COPIES||!seed)return CHOICE;
 enum {N=2*PIECE+128,ALL=N+128};int r=bad(work,worksize,2*ALL,8);if(r)return r;
 uint8_t *a=AT(work),*b=a+ALL;uint32_t s=seed;static const uint8_t OFF[3]={0,8,32};
 for(int i=0;i<3;i++)for(int j=0;j<3;j++)for(int write=0;write<2;write++){
  uint8_t *d=b+OFF[i],*from=a+OFF[j];int n=write?N:PIECE,k=0;
  for(int x=0;x<ALL;x+=4)*(uint32_t*)(a+x)=next(&s);
  memset(b,0xa5,ALL);
  if(write)bench_write(d,from,N,way);else bench_read(d,from,N,way);
  // Reading leaves the last piece, 128 bytes, on top of the one before. Writing repeats the first.
  for(int x=0;x<n;x++)k|=d[x]!=from[write?x%PIECE:x<128?x+2*PIECE:x+PIECE];
  for(uint8_t *x=b;x<b+ALL;x++)if(x<d||x>=d+n)k|=*x!=0xa5;
  if(k)r=DIFFERENT;
 }
 if(r)copypassed[way]=2;else if(!copypassed[way])copypassed[way]=1;
 return r;
}
static jlong copy(jlong p,jint size,jint at,jint bytes,jlong work,jint worksize,jint way,int write){
 if(!seen())return PROCESSOR;
 if(way<0||way>=COPIES||at<0||at&7||bytes<128||bytes&127||bytes>4<<20)return CHOICE;
 int r=bad(p,size,at+(jlong)bytes,8);if(!r)r=bad(work,worksize,PIECE,8);
 if(r)return r;
 if(!apart(p+at,bytes,work,PIECE))return OVERLAP;
 if(copypassed[way]!=1)return UNCHECKED;
 int64_t a=nano();if(write)bench_write(AT(p)+at,AT(work),bytes,way);else bench_read(AT(work),AT(p)+at,bytes,way);
 return nano()-a;
}
CALL(jlong,read)(JNIEnv *e,jclass t,jlong p,jint size,jint at,jint bytes,jlong work,jint worksize,jint way){return copy(p,size,at,bytes,work,worksize,way,0);}
CALL(jlong,write)(JNIEnv *e,jclass t,jlong p,jint size,jint at,jint bytes,jlong work,jint worksize,jint way){return copy(p,size,at,bytes,work,worksize,way,1);}
CALL(jint,passes)(JNIEnv *e,jclass t,jlong p,jint size,jint at,jint bytes,jlongArray ns){
 int n=ns?(*e)->GetArrayLength(e,ns):0;jlong x[16];
 if(n<2||n>16||at<0||at&3||bytes<32||bytes&31||bytes>1<<20)return CHOICE;
 int r=bad(p,size,at+(jlong)bytes,4);if(r)return r;
 const volatile uint32_t *d=(const volatile uint32_t*)(AT(p)+at);int m=bytes>>2;
 for(int k=0;k<n;k++){int64_t a=nano();for(int i=0;i<m;i+=8)(void)d[i];x[k]=nano()-a;}      // one word of every 32 bytes
 (*e)->SetLongArrayRegion(e,ns,0,n,x);return 0;
}
