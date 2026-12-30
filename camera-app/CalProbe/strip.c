// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
#include <jni.h>
#include <stdint.h>
static inline int clip(int v){return v<0?0:v>255?255:v;}
static inline int q(int v){return (v+32768)>>16;}
static uint32_t sample(const jint *lut,int y,int u,int v){
 int x=(4096*clip(y+q(91881*v))+127)/255;
 int z=(4096*clip(y+q(116130*u))+127)/255;
 y=(4096*clip(y-q(22554*u+46802*v))+127)/255;
 int a=x==4096?15:x>>8,b=y==4096?15:y>>8,c=z==4096?15:z>>8;
 int p=a+17*b+289*c,i=1,j=17,k=289,t;
 x-=a*256;y-=b*256;z-=c*256;
 if(x<y){t=x;x=y;y=t;t=i;i=j;j=t;}
 if(y<z){t=y;y=z;z=t;t=j;j=k;k=t;}
 if(x<y){t=x;x=y;y=t;t=i;i=j;j=t;}
 uint32_t m=lut[p],n=lut[p+i],o=lut[p+i+j],r=lut[p+307];
 #define MIX(mask,rounding) (((((m&mask)*(256-x)+(n&mask)*(x-y)+(o&mask)*(y-z)+(r&mask)*z+rounding)>>8)&mask))
 return MIX(0xff00ffu,0x800080u)|MIX(0xff00u,0x8000u);
}
static int luma(uint32_t c){return 19595*(c>>16)+38470*((c>>8)&255)+7471*(c&255);}
JNIEXPORT jboolean JNICALL Java_cam_alder_intercept_GoldLut_transform(JNIEnv* e,jclass type,jbyteArray data,jintArray table){
 if(!data||!table||(*e)->GetArrayLength(e,data)!=96512||(*e)->GetArrayLength(e,table)!=4913)return JNI_FALSE;
 jint* lut=(*e)->GetIntArrayElements(e,table,0);
 if(!lut)return JNI_FALSE;
 jbyte* bytes=(*e)->GetByteArrayElements(e,data,0);
 if(!bytes){(*e)->ReleaseIntArrayElements(e,table,lut,JNI_ABORT);return JNI_FALSE;}
 uint8_t* d=(uint8_t*)bytes;
 for(int i=0;i<96000;i+=4){
   int u=d[i]-128,v=d[i+2]-128;
   uint32_t a=sample(lut,d[i+1],u,v),b=sample(lut,d[i+3],u,v);
   int y=luma(a),z=luma(b),s=(y+z+128)>>8;
   d[i]=clip(128+q((((int)((a&255)+(b&255))<<8)-s)*72));
   d[i+1]=q(y);
   d[i+2]=clip(128+q((((int)((a>>16)+(b>>16))<<8)-s)*91));
   d[i+3]=q(z);
 }
 (*e)->ReleaseByteArrayElements(e,data,bytes,0);
 (*e)->ReleaseIntArrayElements(e,table,lut,JNI_ABORT);
 return JNI_TRUE;
}

// Store signed Y, Cb and Cr changes for each 4x4x4 bin, preserving
// fine input variations instead of replacing colours with bin centres.
JNIEXPORT jboolean JNICALL Java_cam_alder_intercept_GoldLut_build(JNIEnv* e,jclass type,jintArray table,jintArray cache){
 if(!table||!cache||(*e)->GetArrayLength(e,table)!=4913||(*e)->GetArrayLength(e,cache)!=262144)return JNI_FALSE;
 jint* lut=(*e)->GetIntArrayElements(e,table,0);
 if(!lut)return JNI_FALSE;
 jint* map=(*e)->GetIntArrayElements(e,cache,0);
 if(map){
  for(int i=0;i<262144;i++){
   int u=((i>>12)*4+2)-128,v=(((i>>6)&63)*4+2)-128,y=(i&63)*4+2;
   uint32_t c=sample(lut,y,u,v);
   int l=luma(c),s=(2*l+128)>>8;
   int du=clip(128+q((((int)(c&255)<<9)-s)*72))-128-u;
   int dv=clip(128+q((((int)(c>>16)<<9)-s)*91))-128-v;
   map[i]=(q(l)-y+256)|((du+256)<<10)|((dv+256)<<20);
  }
  (*e)->ReleaseIntArrayElements(e,cache,map,0);
 }
 (*e)->ReleaseIntArrayElements(e,table,lut,JNI_ABORT);
 return map!=0;
}
JNIEXPORT jboolean JNICALL Java_cam_alder_intercept_GoldLut_fast(JNIEnv* e,jclass type,jbyteArray data,jintArray cache){
 if(!data||!cache||(*e)->GetArrayLength(e,data)!=96512||(*e)->GetArrayLength(e,cache)!=262144)return JNI_FALSE;
 jint* map=(*e)->GetIntArrayElements(e,cache,0);
 if(!map)return JNI_FALSE;
 jbyte* bytes=(*e)->GetByteArrayElements(e,data,0);
 if(bytes){
  uint8_t* d=(uint8_t*)bytes;
  for(int i=0;i<96000;i+=4){
   int p=((d[i]>>2)<<12)|((d[i+2]>>2)<<6);
   int a=map[p+(d[i+1]>>2)],b=map[p+(d[i+3]>>2)];
   d[i+1]=clip(d[i+1]+(a&1023)-256);
   d[i+3]=clip(d[i+3]+(b&1023)-256);
   d[i]=clip(d[i]+((((a>>10)&1023)+((b>>10)&1023)+1)>>1)-256);
   d[i+2]=clip(d[i+2]+(((a>>20)+(b>>20)+1)>>1)-256);
  }
  (*e)->ReleaseByteArrayElements(e,data,bytes,0);
 }
 (*e)->ReleaseIntArrayElements(e,cache,map,JNI_ABORT);
 return bytes!=0;
}
// Same arithmetic as fast(), over a slice of a larger array.
JNIEXPORT jboolean JNICALL Java_cam_alder_intercept_GoldLut_slice(JNIEnv* e,jclass type,jbyteArray data,jint from,jint count,jintArray cache){
 if(!data||!cache||from<0||count<=0||(count&3)||from>(*e)->GetArrayLength(e,data)-count||(*e)->GetArrayLength(e,cache)!=262144)return JNI_FALSE;
 jint* map=(*e)->GetIntArrayElements(e,cache,0);
 if(!map)return JNI_FALSE;
 jbyte* bytes=(*e)->GetByteArrayElements(e,data,0);
 if(bytes){
  uint8_t *d=(uint8_t*)bytes+from,*end=d+count;
  for(;d<end;d+=4){
   int p=((d[0]>>2)<<12)|((d[2]>>2)<<6);
   int a=map[p+(d[1]>>2)],b=map[p+(d[3]>>2)];
   d[1]=clip(d[1]+(a&1023)-256);
   d[3]=clip(d[3]+(b&1023)-256);
   d[0]=clip(d[0]+((((a>>10)&1023)+((b>>10)&1023)+1)>>1)-256);
   d[2]=clip(d[2]+(((a>>20)+(b>>20)+1)>>1)-256);
  }
  (*e)->ReleaseByteArrayElements(e,data,bytes,0);
 }
 (*e)->ReleaseIntArrayElements(e,cache,map,JNI_ABORT);
 return bytes!=0;
}
// Offsets over a slice of a direct buffer, so worker threads need no array copies.
JNIEXPORT jboolean JNICALL Java_cam_alder_intercept_GoldLut_direct(JNIEnv* e,jclass type,jobject data,jint from,jint count,jobject table){
 uint8_t *base=(*e)->GetDirectBufferAddress(e,data);
 const int32_t *map=(*e)->GetDirectBufferAddress(e,table);
 if(!base||!map||from<0||count<=0||(count&3)||from>(*e)->GetDirectBufferCapacity(e,data)-count||(*e)->GetDirectBufferCapacity(e,table)<1048576)return JNI_FALSE;
 uint8_t *d=base+from,*end=d+count;
 for(;d<end;d+=4){
  int p=((d[0]>>2)<<12)|((d[2]>>2)<<6);
  int a=map[p+(d[1]>>2)],b=map[p+(d[3]>>2)];
  d[1]=clip(d[1]+(a&1023)-256);
  d[3]=clip(d[3]+(b&1023)-256);
  d[0]=clip(d[0]+((((a>>10)&1023)+((b>>10)&1023)+1)>>1)-256);
  d[2]=clip(d[2]+(((a>>20)+(b>>20)+1)>>1)-256);
 }
 return JNI_TRUE;
}

// ---- Table size test. Tables live in native memory, outside the 24 MB Java heap. ----
#include <stdlib.h>
#define CLS(name) Java_cam_alder_intercept_TableTest_##name
static int bytesPer(int direct){return direct?3:4;}
JNIEXPORT jlong JNICALL CLS(make)(JNIEnv* e,jclass t,jint bits,jboolean direct){
 if(bits<6||bits>8||(direct&&bits!=8))return 0;
 return (jlong)(intptr_t)malloc(((size_t)bytesPer(direct))<<(3*bits));
}
JNIEXPORT void JNICALL CLS(drop)(JNIEnv* e,jclass t,jlong p){free((void*)(intptr_t)p);}
JNIEXPORT jboolean JNICALL CLS(fill)(JNIEnv* e,jclass t,jlong p,jint bits,jboolean direct,jint u0,jint u1,jintArray table){
 int n=1<<bits,s=8-bits,mid=(1<<s)>>1;
 if(!p||u0<0||u1>n||(*e)->GetArrayLength(e,table)!=4913)return JNI_FALSE;
 jint lut[4913];
 (*e)->GetIntArrayRegion(e,table,0,4913,lut);
 for(int a=u0;a<u1;a++)for(int b=0;b<n;b++)for(int c=0;c<n;c++){
  int u=(a<<s)+mid-128,v=(b<<s)+mid-128,y=(c<<s)+mid;
  uint32_t k=sample(lut,y,u,v);
  int l=luma(k),m=(2*l+128)>>8,Y=q(l);
  int U=clip(128+q((((int)(k&255)<<9)-m)*72)),V=clip(128+q((((int)(k>>16)<<9)-m)*91));
  size_t i=((((size_t)a<<bits)|b)<<bits)|c;
  if(direct){uint8_t *o=(uint8_t*)(intptr_t)p+3*i;o[0]=Y;o[1]=U;o[2]=V;}
  else ((int32_t*)(intptr_t)p)[i]=(Y-y+256)|((U-128-u+256)<<10)|((V-128-v+256)<<20);
 }
 return JNI_TRUE;
}
static inline void offsets(uint8_t *d,uint8_t *end,const int32_t *map,int bits){
 int s=8-bits;
 for(;d<end;d+=4){
  int p=((d[0]>>s)<<(2*bits))|((d[2]>>s)<<bits);
  int a=map[p+(d[1]>>s)],b=map[p+(d[3]>>s)];
  d[1]=clip(d[1]+(a&1023)-256);
  d[3]=clip(d[3]+(b&1023)-256);
  d[0]=clip(d[0]+((((a>>10)&1023)+((b>>10)&1023)+1)>>1)-256);
  d[2]=clip(d[2]+(((a>>20)+(b>>20)+1)>>1)-256);
 }
}
JNIEXPORT jboolean JNICALL CLS(run)(JNIEnv* e,jclass t,jlong p,jint bits,jboolean direct,jobject data,jint count){
 uint8_t *d=(*e)->GetDirectBufferAddress(e,data);
 if(!p||!d||count<=0||(count&3)||count>(*e)->GetDirectBufferCapacity(e,data))return JNI_FALSE;
 uint8_t *end=d+count;
 const void *m=(const void*)(intptr_t)p;
 if(direct){
  const uint8_t *map=m;
  for(;d<end;d+=4){
   int i=(d[0]<<16)|(d[2]<<8);
   const uint8_t *a=map+3*(i+d[1]),*b=map+3*(i+d[3]);
   d[1]=a[0];d[3]=b[0];
   d[0]=(a[1]+b[1]+1)>>1;d[2]=(a[2]+b[2]+1)>>1;
  }
 }else if(bits==6)offsets(d,end,m,6);
 else if(bits==7)offsets(d,end,m,7);
 else offsets(d,end,m,8);
 return JNI_TRUE;
}

// ---- 64-step table in packed form, see packed.h ----
#include "packed.h"
#ifdef __arm__
void packed_run7(uint32_t *p,int words,const uint32_t *map,int row);
#else
static void packed_run7(uint32_t *p,int words,const uint32_t *map,int row){packed_loop(p,words,map,row);}
#endif
#define PCK(name) Java_cam_alder_intercept_PackedLut_##name
static inline uint32_t inv(int v){return (uint32_t)(~(v<-128?-128:v>127?127:v)&255);}
JNIEXPORT jlong JNICALL PCK(make)(JNIEnv* e,jclass t){return (jlong)(intptr_t)malloc(4u<<18);}
JNIEXPORT void JNICALL PCK(drop)(JNIEnv* e,jclass t,jlong p){free((void*)(intptr_t)p);}
// Like sample(), but keeps 8 fractional bits. Rounding only once, at the end, avoids small colour jumps.
static inline int pos(int v){v=v<0?0:v>65280?65280:v;return (v*4112+32768)>>16;}
static void fine(const jint *lut,int y,int u,int v,int *R,int *G,int *B){
 int x=pos(256*y+((91881*v)>>8)),z=pos(256*y+((116130*u)>>8));
 y=pos(256*y-((22554*u+46802*v)>>8));
 int a=x>=4096?15:x>>8,b=y>=4096?15:y>>8,c=z>=4096?15:z>>8;
 int p=a+17*b+289*c,i=1,j=17,k=289,t;
 x-=a*256;y-=b*256;z-=c*256;
 if(x<y){t=x;x=y;y=t;t=i;i=j;j=t;}
 if(y<z){t=y;y=z;z=t;t=j;j=k;k=t;}
 if(x<y){t=x;x=y;y=t;t=i;i=j;j=t;}
 uint32_t m=lut[p],n=lut[p+i],o=lut[p+i+j],r=lut[p+307];
 #define CH(s) (int)(((m>>s)&255)*(256-x)+((n>>s)&255)*(x-y)+((o>>s)&255)*(y-z)+((r>>s)&255)*z)
 *R=CH(16);*G=CH(8);*B=CH(0);
}
static void packed_fill(const jint *lut,uint32_t *o){
 for(int a=0;a<64;a++)for(int b=0;b<64;b++)for(int c=0;c<64;c++){
  int u=4*a-128,v=4*b-128,y=4*c,R,G,B;
  fine(lut,y,u,v,&R,&G,&B);
  int l=(1225*R+2404*G+467*B+2048)>>12;
  int U=clip(128+((((B-l)*144)+32768)>>16))-128-u,V=clip(128+((((R-l)*183)+32768)>>16))-128-v;
  uint32_t Y=inv(((l+128)>>8)-y);
  *o++=inv(U)|(Y<<8)|(inv(V)<<16)|(Y<<24);
 }
}
__attribute__((visibility("hidden"))) void wide_fill(const jint *lut,uint32_t *o){
 for(int a=0;a<64;a++)for(int b=0;b<64;b++)for(int c=0;c<128;c++){
  int u=4*a-128,v=4*b-128,y=2*c,R,G,B;
  fine(lut,y,u,v,&R,&G,&B);
  int l=(1225*R+2404*G+467*B+2048)>>12;
  int U=clip(128+((((B-l)*144)+32768)>>16))-128-u,V=clip(128+((((R-l)*183)+32768)>>16))-128-v;
  uint32_t Y=inv(((l+128)>>8)-y);
  *o++=inv(U)|(Y<<8)|(inv(V)<<16)|(Y<<24);
 }
}
__attribute__((visibility("hidden"))) void node_fill(const jint *lut,uint32_t *o,const int *un,const int *vn,int ny){
 for(int a=0;a<64;a++)for(int b=0;b<64;b++)for(int c=0;c<ny;c++){
  int u=un[a]-128,v=vn[b]-128,y=c*(256/ny),R,G,B;
  fine(lut,y,u,v,&R,&G,&B);
  int l=(1225*R+2404*G+467*B+2048)>>12;
  int U=clip(128+((((B-l)*144)+32768)>>16))-128-u,V=clip(128+((((R-l)*183)+32768)>>16))-128-v;
  uint32_t Y=inv(((l+128)>>8)-y);
  *o++=inv(U)|(Y<<8)|(inv(V)<<16)|(Y<<24);
 }
}
JNIEXPORT jboolean JNICALL PCK(fill)(JNIEnv* e,jclass t,jlong p,jintArray table){
 if(!p||(*e)->GetArrayLength(e,table)!=4913)return JNI_FALSE;
 jint lut[4913];
 (*e)->GetIntArrayRegion(e,table,0,4913,lut);
 packed_fill(lut,(uint32_t*)(intptr_t)p);
 return JNI_TRUE;
}
JNIEXPORT jboolean JNICALL PCK(run)(JNIEnv* e,jclass t,jlong p,jobject data,jint from,jint count,jint row,jboolean seven){
 uint8_t *d=(*e)->GetDirectBufferAddress(e,data);
 if(!p||!d||from<0||count<=0||(count&3)||(jlong)from+count>(*e)->GetDirectBufferCapacity(e,data))return JNI_FALSE;
 d+=from;
 if((uintptr_t)d&3)return JNI_FALSE;
 const uint32_t *map=(const uint32_t*)(intptr_t)p;
 if(seven)packed_run7((uint32_t*)d,count>>2,map,row);else packed_loop((uint32_t*)d,count>>2,map,row);
 return JNI_TRUE;
}
#ifdef __arm__
void kind_run7(uint32_t *p,int words,const uint32_t *map,int row,int kind);
#else
static void kind_run7(uint32_t *p,int words,const uint32_t *map,int row,int kind){kind_loop(p,words,map,row,kind);}
#endif
JNIEXPORT jboolean JNICALL PCK(go)(JNIEnv* e,jclass t,jlong p,jobject data,jint count,jint row,jint kind,jboolean seven){
 uint8_t *d=(*e)->GetDirectBufferAddress(e,data);
 if(!p||!d||count<=0||(count&3)||kind<0||kind>5||count>(*e)->GetDirectBufferCapacity(e,data)||((uintptr_t)d&3))return JNI_FALSE;
 const uint32_t *map=(const uint32_t*)(intptr_t)p;
 if(seven)kind_run7((uint32_t*)d,count>>2,map,row,kind);else kind_loop((uint32_t*)d,count>>2,map,row,kind);
 return JNI_TRUE;
}
// Work memory outside the 24 MB Java heap. Touched once so the first photo does not pay for it.
JNIEXPORT jlong JNICALL PCK(reserve)(JNIEnv* e,jclass t,jint bytes){
 volatile char *p=malloc(bytes);
 if(p)for(int i=0;i<bytes;i+=4096)p[i]=0;
 return (jlong)(intptr_t)p;
}
// The same without touching it, so the app can take it a little at a time.
JNIEXPORT jlong JNICALL PCK(room)(JNIEnv* e,jclass t,jint bytes){return (jlong)(intptr_t)malloc(bytes);}
JNIEXPORT jobject JNICALL PCK(wrap)(JNIEnv* e,jclass t,jlong p,jint bytes){return (*e)->NewDirectByteBuffer(e,(void*)(intptr_t)p,bytes);}
// Asks for processor cores for the calling thread only. Returns the cores it then has.
#ifdef __arm__
#include <unistd.h>
#include <sys/syscall.h>
// The core the calling thread is on right now, or -1.
JNIEXPORT jint JNICALL PCK(cpu)(JNIEnv* e,jclass t){unsigned c=0;return syscall(345,&c,0,0)<0?-1:(jint)c;}
// Drops a file from the system's memory, so the next read really comes from the card. ARM order: fd, advice, from, length.
#include <fcntl.h>
JNIEXPORT jint JNICALL PCK(forget)(JNIEnv* e,jclass t,jstring path){
 const char *s=(*e)->GetStringUTFChars(e,path,0);if(!s)return -1;
 int f=open(s,O_RDONLY),r=-1;(*e)->ReleaseStringUTFChars(e,path,s);
 if(f>=0){r=syscall(270,f,4,0,0,0,0);close(f);}
 return r;
}
#include <errno.h>
#include <time.h>
#include <sys/stat.h>
JNIEXPORT jint JNICALL PCK(card)(JNIEnv* e,jclass t,jstring path,jobject from,jint bytes,jint step,jint mode){
 char *d=(*e)->GetDirectBufferAddress(e,from);const char *s;struct timespec a,b;int f,r=0;
 if(!d||bytes<=0||step<=0||(*e)->GetDirectBufferCapacity(e,from)<bytes)return -EINVAL;
 if(mode&2&&((intptr_t)d&4095||step&4095||bytes&4095))return -EINVAL;
 s=(*e)->GetStringUTFChars(e,path,0);if(!s)return -ENOMEM;
 clock_gettime(CLOCK_MONOTONIC,&a);
 f=open(s,O_WRONLY|(mode&1?O_CREAT|O_EXCL:0)|(mode&2?0200000:0),0666);if(f<0)r=-errno;
 (*e)->ReleaseStringUTFChars(e,path,s);if(r)return r;
 for(int at=0;at<bytes&&!r;){int n=bytes-at<step?bytes-at:step,w=write(f,d+at,n);if(w<0){if(errno!=EINTR)r=-errno;}else if(!w)r=-EIO;else at+=w;}
 if(fsync(f)&&!r)r=-errno;if(close(f)&&!r)r=-errno;
 clock_gettime(CLOCK_MONOTONIC,&b);
 return r?r:(jint)((b.tv_sec-a.tv_sec)*1000+(b.tv_nsec-a.tv_nsec)/1000000);
}
// A new file that is written in several calls, straight from memory. All three return a negative error number.
JNIEXPORT jint JNICALL PCK(begin)(JNIEnv* e,jclass t,jstring path){
 const char *s=(*e)->GetStringUTFChars(e,path,0);int f;if(!s)return -ENOMEM;
 f=open(s,O_WRONLY|O_CREAT|O_EXCL,0666);if(f<0)f=-errno;(*e)->ReleaseStringUTFChars(e,path,s);return f;
}
JNIEXPORT jint JNICALL PCK(add)(JNIEnv* e,jclass t,jint f,jobject from,jint at,jint bytes){
 char *d=(*e)->GetDirectBufferAddress(e,from);
 if(!d||at<0||bytes<=0||(*e)->GetDirectBufferCapacity(e,from)-at<bytes)return -EINVAL;
 for(int end=at+bytes;at<end;){int w=write(f,d+at,end-at);if(w<0){if(errno!=EINTR)return -errno;}else if(!w)return -EIO;else at+=w;}
 return bytes;
}
// One number for all names in a folder, in any order. Listing them in Java made hundreds of strings each time.
#include <dirent.h>
JNIEXPORT jlong JNICALL PCK(names)(JNIEnv* e,jclass t,jstring path){
 const char *s=(*e)->GetStringUTFChars(e,path,0);if(!s)return -1;
 DIR *d=opendir(s);(*e)->ReleaseStringUTFChars(e,path,s);if(!d)return -1;
 uint64_t all=1;struct dirent *x;
 while((x=readdir(d))){uint64_t h=1469598103934665603ULL;for(const char *c=x->d_name;*c;c++)h=(h^(uint8_t)*c)*1099511628211ULL;all+=h^(h>>29);}
 closedir(d);return (jlong)(all&0x7fffffffffffffffULL);
}
JNIEXPORT jint JNICALL PCK(end)(JNIEnv* e,jclass t,jint f){int r=fsync(f)?-errno:0;if(close(f)&&!r)r=-errno;return r;}
JNIEXPORT jint JNICALL PCK(cores)(JNIEnv* e,jclass t,jint mask){
 unsigned long m[4]={(unsigned long)mask,0,0,0};
 if(mask)syscall(241,0,4,m);
 m[0]=0;
 return syscall(242,0,sizeof m,m)<0?-1:(jint)m[0];
}
#else
JNIEXPORT jint JNICALL PCK(cores)(JNIEnv* e,jclass t,jint mask){return 1;}
JNIEXPORT jint JNICALL PCK(card)(JNIEnv* e,jclass t,jstring p,jobject f,jint b,jint s,jint m){return -38;}
#endif
// ---- The look inside a RAW ----
#include "rawlook.h"
#include "rawnoise.h"
#ifdef __arm__
void raw_run7(uint32_t *p,int rows,const uint32_t *map,const uint8_t *dither,int row);
void raw_dng7(uint32_t *p,int rows,const uint32_t *map,const uint8_t *dither,int row,uint8_t *out);
#else
#define raw_run7 raw_loop
#define raw_dng7 raw_dng
#endif
#define RWL(name) Java_cam_alder_intercept_RawLook_##name
JNIEXPORT jint JNICALL RWL(size)(JNIEnv* e,jclass t){return RAW_BYTES;}
// p: RAW_BYTES. places: 256 places of the steps for red, green and blue.
JNIEXPORT jboolean JNICALL RWL(lists)(JNIEnv* e,jclass t,jlong p,jshortArray places){
 jshort n[256];if(!p||(*e)->GetArrayLength(e,places)!=256)return JNI_FALSE;(*e)->GetShortArrayRegion(e,places,0,256,n);return raw_lists((uint32_t*)(intptr_t)p,(const uint16_t*)n)?JNI_TRUE:JNI_FALSE;
}
// data: the sensor's data from byte "at" on. row and rows are even.
JNIEXPORT jboolean JNICALL RWL(run)(JNIEnv* e,jclass t,jlong p,jobject data,jint at,jint row,jint rows,jboolean seven){
 uint8_t *d=(*e)->GetDirectBufferAddress(e,data);
 if(!p||!d||at<0||row<0||rows<=0||((row|rows)&1)||at+(jlong)(row+rows)*RAW_W>(*e)->GetDirectBufferCapacity(e,data))return JNI_FALSE;
 d+=at+(size_t)row*RAW_W;if((uintptr_t)d&3)return JNI_FALSE;const uint32_t *m=(const uint32_t*)(intptr_t)p;
 if(seven)raw_run7((uint32_t*)d,rows,m,RAWNOISE,row);else raw_loop((uint32_t*)d,rows,m,RAWNOISE,row);
 return JNI_TRUE;
}
// The same look, with the result as 11 bits per pixel in out, from byte "to" on. The photo stays as it is.
JNIEXPORT jboolean JNICALL RWL(pack)(JNIEnv* e,jclass t,jlong p,jobject data,jint at,jint row,jint rows,jobject out,jint to,jboolean seven){
 uint8_t *d=(*e)->GetDirectBufferAddress(e,data),*o=(*e)->GetDirectBufferAddress(e,out);
 if(!p||!d||!o||at<0||row<0||rows<=0||to<0||((row|rows)&1)||at+(jlong)(row+rows)*RAW_W>(*e)->GetDirectBufferCapacity(e,data)||to+(jlong)rows*RAW_ROW>(*e)->GetDirectBufferCapacity(e,out))return JNI_FALSE;
 d+=at+(size_t)row*RAW_W;o+=to;if(((uintptr_t)d|(uintptr_t)o)&3)return JNI_FALSE;const uint32_t *m=(const uint32_t*)(intptr_t)p;
 if(seven)raw_dng7((uint32_t*)d,rows,m,RAWNOISE,row,o);else raw_dng((uint32_t*)d,rows,m,RAWNOISE,row,o);
 return JNI_TRUE;
}
