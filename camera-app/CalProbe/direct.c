// umbraLUT. Parts Copyright (C) 2026 EnglandLobster (Sony LUT Camera), the rest Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, see CREDITS.md and NOTICE.md.
// Opens the memory of a picture or buffer that Sony's software gave to this app, with Sony's own function for that.
// Names and order of the calls as in native/device_memory*.hpp of Sony LUT Camera, revision ebe1a81, GPL-3.0. Written new in C.
#include <jni.h>
#include <stdlib.h>
#ifdef __arm__
#include <dlfcn.h>
#endif
#include "direct.h"
#ifdef __arm__
void direct_rows7(uint8_t *d,int stride,uint8_t *to,int tostride,int width,int rows,const uint32_t *map,int row,int kind,int todo,int way,int64_t *ns);
void direct_fetch7(uint8_t *d,const uint8_t *s,unsigned n);
void look_row7(uint32_t *p,int words,const uint32_t *map,int row,int kind);
#else
#define direct_fetch7(d,s,n) memcpy(d,s,n)
#define direct_rows7 rows_loop
#define look_row7 look_row
#endif
typedef int (*Map)(void*,unsigned,unsigned,void**,void**,unsigned*,int*);
typedef int (*Unmap)(void*,void*,unsigned,int);
typedef struct {uint8_t *data;unsigned size;void *util,*base;unsigned mapped;int fd;Unmap unmap;} Open;
#define DIR(name) Java_cam_alder_intercept_Direct_##name
static jlong fail(JNIEnv *e,const char *s){jclass c=(*e)->FindClass(e,"java/io/IOException");if(c)(*e)->ThrowNew(e,c,s);return 0;}
JNIEXPORT jlong JNICALL DIR(map)(JNIEnv *e,jclass t,jint address,jint bytes){
 if(!address||bytes<=0||bytes>50331648)return fail(e,"Address or size");
#ifdef __arm__
 void *lib=dlopen("libcameraseq.so",RTLD_NOW);if(!lib)return fail(e,"No libcameraseq");
 void *(*get)(void)=(void*(*)(void))dlsym(lib,"_ZN6scalar13CameraSeqUtil11getInstanceEv");
 Map map=(Map)dlsym(lib,"_ZN6scalar13CameraSeqUtil15mapSharedMemoryEjjPPvS2_PjPi");
 Unmap unmap=(Unmap)dlsym(lib,"_ZN6scalar13CameraSeqUtil17unmapSharedMemoryEPvji");
 if(!get||!map||!unmap)return fail(e,"This firmware has no direct access");
 void *util=get();if(!util)return fail(e,"No access service");
 Open *o=calloc(1,sizeof *o);if(!o)return fail(e,"Memory");
 void *data=0;o->fd=-1;o->util=util;o->unmap=unmap;
 if(!map(util,(unsigned)address,(unsigned)bytes,&data,&o->base,&o->mapped,&o->fd)){free(o);return fail(e,"Access refused");}
 uintptr_t a=(uintptr_t)data,b=(uintptr_t)o->base;
 if(!data||!b||a<b||a-b>o->mapped||o->mapped-(a-b)<(unsigned)bytes||(a&7)){if(b)unmap(util,o->base,o->mapped,o->fd);free(o);return fail(e,"Access with a wrong size");}
 o->data=data;o->size=bytes;return (jlong)(intptr_t)o;
#else
 return fail(e,"Only on the camera");
#endif
}
// For the simulated camera: memory of its own in place of the chip's.
JNIEXPORT jlong JNICALL DIR(pretend)(JNIEnv *e,jclass t,jlong p,jint bytes){
 Open *o=p?calloc(1,sizeof *o):0;if(!o)return fail(e,"Memory");o->data=(uint8_t*)(intptr_t)p;o->size=bytes;return (jlong)(intptr_t)o;
}
JNIEXPORT void JNICALL DIR(unmap)(JNIEnv *e,jclass t,jlong p){Open *o=(Open*)(intptr_t)p;if(!o)return;if(o->unmap)o->unmap(o->util,o->base,o->mapped,o->fd);free(o);}
static int inside(const Open *o,int at,int stride,int width,int rows){
 return o&&at>=0&&!(at&7)&&width>0&&width<=12288&&!(width&7)&&stride>=width&&!(stride&7)&&rows>0&&at+(int64_t)(rows-1)*stride+width<=o->size;
}
JNIEXPORT jboolean JNICALL DIR(rows)(JNIEnv *e,jclass t,jlong p,jint at,jint stride,jlong q,jint out,jint outstride,jint width,jint rows,jlong map,jint row,jint kind,jint todo,jint way,jboolean seven,jlongArray time){
 Open *o=(Open*)(intptr_t)p,*u=(Open*)(intptr_t)q;int64_t ns[3]={0,0,0};jlong old[3];
 if(!inside(o,at,stride,width,rows)||!inside(u,out,outstride,width,rows)||(way==0&&(u!=o||out!=at))||((todo&2)&&!map)||kind<0||kind>18||way<0||way>2||(way==0&&todo!=7))return JNI_FALSE;
 if(seven)direct_rows7(o->data+at,stride,u->data+out,outstride,width,rows,(const uint32_t*)(intptr_t)map,row,kind,todo,way,ns);
 else rows_loop(o->data+at,stride,u->data+out,outstride,width,rows,(const uint32_t*)(intptr_t)map,row,kind,todo,way,ns);
 (*e)->GetLongArrayRegion(e,time,0,3,old);for(int i=0;i<3;i++)old[i]+=ns[i];(*e)->SetLongArrayRegion(e,time,0,3,old);
 return JNI_TRUE;
}
// The look on rows without gaps in normal memory, line bytes each. The same kinds as above.
JNIEXPORT jboolean JNICALL DIR(tint)(JNIEnv *e,jclass t,jlong map,jobject data,jint count,jint line,jint row,jint kind,jboolean seven){
 uint8_t *d=(*e)->GetDirectBufferAddress(e,data);
 if(!map||!d||line<=0||(line&3)||count<=0||count%line||count>(*e)->GetDirectBufferCapacity(e,data)||kind<0||kind>18||((uintptr_t)d&3))return JNI_FALSE;
 for(int at=0;at<count;at+=line,row++)if(seven)look_row7((uint32_t*)(d+at),line>>2,(const uint32_t*)(intptr_t)map,row,kind);else look_row((uint32_t*)(d+at),line>>2,(const uint32_t*)(intptr_t)map,row,kind);
 return JNI_TRUE;
}
// Behind the 524288 entries of an ALT2 look. steps: its 256 places. Returns the kind to use, 0 when they are not in order.
JNIEXPORT jint JNICALL DIR(lists)(JNIEnv *e,jclass t,jlong p,jbyteArray steps){
 jbyte n[256];if(!p||(*e)->GetArrayLength(e,steps)!=256)return 0;(*e)->GetByteArrayRegion(e,steps,0,256,n);return look_lists((uint32_t*)(intptr_t)p,(const uint8_t*)n);
}
JNIEXPORT jint JNICALL DIR(size)(JNIEnv *e,jclass t){return LOOK_WORDS*4;}
// A checksum of rows, read one row at a time.
JNIEXPORT jlong JNICALL DIR(sum)(JNIEnv *e,jclass t,jlong p,jint at,jint stride,jint width,jint rows){
 Open *o=(Open*)(intptr_t)p;if(!inside(o,at,stride,width,rows))return fail(e,"Rows to check");
 uint32_t x[3072],a=1,b=0;
 for(int y=0;y<rows;y++){memcpy(x,o->data+at+(size_t)y*stride,width);for(int i=0;i<width>>2;i++){a=(a^x[i])*16777619u;b+=a;}}
 return ((jlong)a<<32)|b;
}
// Rows into normal memory without gaps. into: from byte "to" on.
JNIEXPORT jboolean JNICALL DIR(take)(JNIEnv *e,jclass t,jlong p,jint at,jint stride,jint width,jint rows,jobject into,jint to){
 Open *o=(Open*)(intptr_t)p;uint8_t *d=(*e)->GetDirectBufferAddress(e,into);
 if(!inside(o,at,stride,width,rows)||!d||to<0||to+(jlong)width*rows>(*e)->GetDirectBufferCapacity(e,into))return JNI_FALSE;
 for(int y=0;y<rows;y++)memcpy(d+to+(size_t)y*width,o->data+at+(size_t)y*stride,width);return JNI_TRUE;
}
// A stretch without gaps into normal memory, in bursts.
JNIEXPORT jboolean JNICALL DIR(fetch)(JNIEnv *e,jclass t,jlong p,jint at,jint bytes,jobject into,jint to,jboolean seven){
 Open *o=(Open*)(intptr_t)p;uint8_t *d=(*e)->GetDirectBufferAddress(e,into);
 if(!o||!d||at<0||(at&7)||bytes<=0||at+(jlong)bytes>o->size||to<0||to+(jlong)bytes>(*e)->GetDirectBufferCapacity(e,into))return JNI_FALSE;
 if(seven)direct_fetch7(d+to,o->data+at,bytes);else memcpy(d+to,o->data+at,bytes);return JNI_TRUE;
}
// The same direct buffer: copies a stretch within it.
JNIEXPORT jboolean JNICALL DIR(again)(JNIEnv *e,jclass t,jobject x,jint from,jint to,jint n){
 uint8_t *d=(*e)->GetDirectBufferAddress(e,x);jlong c=(*e)->GetDirectBufferCapacity(e,x);
 if(!d||from<0||to<0||n<=0||(jlong)from+n>c||(jlong)to+n>c||(from<to?from+n>to:to+n>from))return JNI_FALSE;
 memcpy(d+to,d+from,n);return JNI_TRUE;
}
// 64 x 64 colours and 128 brightness steps, 2 MB, from the same 17-step look as the table with 64 steps. Uses fine() of strip.c.
void wide_fill(const jint *lut,uint32_t *o);
JNIEXPORT jboolean JNICALL DIR(wide)(JNIEnv *e,jclass t,jlong p,jintArray table){
 jint lut[4913];if(!p||(*e)->GetArrayLength(e,table)!=4913)return JNI_FALSE;
 (*e)->GetIntArrayRegion(e,table,0,4913,lut);wide_fill(lut,(uint32_t*)(intptr_t)p);return JNI_TRUE;
}
// Sorts a table so that 4 x 4 neighbouring colours lie side by side. steps: 64 or 128.
JNIEXPORT jboolean JNICALL DIR(sort)(JNIEnv *e,jclass t,jlong from,jlong to,jint steps){
 if(!from||!to||(steps!=64&&steps!=128))return JNI_FALSE;
 const uint32_t *a=(const uint32_t*)(intptr_t)from;uint32_t *b=(uint32_t*)(intptr_t)to;
 for(int u=0;u<64;u++)for(int v=0;v<64;v++)memcpy(b+(size_t)(((u>>2)<<8)|((v>>2)<<4)|((u&3)<<2)|(v&3))*steps,a+(size_t)(u*64+v)*steps,steps*4);
 return JNI_TRUE;
}
// A look table with steps at any place, 64 x 64 x ny (64 or 128), and its lists. nodes: 64 for U, 64 for V. Y stays even.
void node_fill(const jint *lut,uint32_t *o,const int *u,const int *v,int ny);
JNIEXPORT jint JNICALL DIR(words)(JNIEnv *e,jclass t,jint ny){return STEP_WORDS(ny);}
JNIEXPORT jboolean JNICALL DIR(uneven)(JNIEnv *e,jclass t,jlong p,jintArray table,jintArray nodes,jint ny){
 jint lut[4913],n[128];if(!p||(ny!=64&&ny!=128)||(*e)->GetArrayLength(e,table)!=4913||(*e)->GetArrayLength(e,nodes)!=128)return JNI_FALSE;
 (*e)->GetIntArrayRegion(e,table,0,4913,lut);(*e)->GetIntArrayRegion(e,nodes,0,128,n);
 for(int i=0;i<128;i++)if(n[i]<0||n[i]>255||(i%64&&n[i]<=n[i-1]))return JNI_FALSE;
 uint32_t *o=(uint32_t*)(intptr_t)p;node_fill(lut,o,(const int*)n,(const int*)n+64,ny);step_lists(o,ny,(const int*)n,(const int*)n+64);return JNI_TRUE;
}
