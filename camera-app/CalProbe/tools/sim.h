// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// The camera's way of applying a look, with steps at any place, and the score against the full look. PC only.
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <cstdint>
#include <cmath>
#include <vector>
#include <string>
#include <map>
#include <array>
#include <algorithm>
#include <functional>
#include <random>
#include <omp.h>
using std::vector;using std::string;typedef vector<int> Axis;
struct Grid{Axis a[3];};                       // JPEG: U, V, Y as 0 to 255. RAW: red, green, blue as 0 to 2047.
template<class T> vector<T> file(const string&f){FILE*h=fopen(f.c_str(),"rb");if(!h){fprintf(stderr,"missing %s\n",f.c_str());exit(1);}fseek(h,0,SEEK_END);long n=ftell(h);rewind(h);vector<T> v(n/sizeof(T));if(fread(v.data(),1,n,h)!=(size_t)n)exit(1);fclose(h);return v;}
static vector<string> lines(const string&f){auto b=file<char>(f);vector<string> v(1);for(char c:b)if(c=='\n')v.push_back("");else if(c!='\r')v.back()+=c;return v;}

// ---- colour ----
static inline float lin1(float e){return e>.04045f?powf((e+.055f)*(1/1.055f),2.4f):e*(1/12.92f);}
static inline float enc1(float y){return y>.0031308f?1.055f*powf(y,1/2.4f)-.055f:12.92f*y;}
static float LIN[256];
struct Plane3{vector<float> x,y,z;Plane3(int n=0):x(n),y(n),z(n){}};
// linear sRGB to CIELAB, D65
static void lab(const float*__restrict r,const float*__restrict g,const float*__restrict b,float*__restrict L,float*__restrict A,float*__restrict B,int n){
 #pragma omp simd
 for(int i=0;i<n;i++){
  float X=(.4124564f*r[i]+.3575761f*g[i]+.1804375f*b[i])*(1/.95047f),Y=.2126729f*r[i]+.7151522f*g[i]+.0721750f*b[i],Z=(.0193339f*r[i]+.1191920f*g[i]+.9503041f*b[i])*(1/1.08883f);
  X=X>0?X:0;Y=Y>0?Y:0;Z=Z>0?Z:0;
  float fx=X>.008856452f?powf(X,1/3.f):7.787037f*X+16/116.f,fy=Y>.008856452f?powf(Y,1/3.f):7.787037f*Y+16/116.f,fz=Z>.008856452f?powf(Z,1/3.f):7.787037f*Z+16/116.f;
  L[i]=116*fy-16;A[i]=500*(fx-fy);B[i]=200*(fy-fz);}
}
static void de2000(const float*__restrict L1,const float*__restrict a1,const float*__restrict b1,const float*__restrict L2,const float*__restrict a2,const float*__restrict b2,float*__restrict o,int n){
 const float P=3.14159265f;
 #pragma omp simd
 for(int i=0;i<n;i++){
  float C1=sqrtf(a1[i]*a1[i]+b1[i]*b1[i]),C2=sqrtf(a2[i]*a2[i]+b2[i]*b2[i]),m=(C1+C2)*.5f,m7=m*m*m*m*m*m*m,G=.5f*(1-sqrtf(m7/(m7+6103515625.f)));
  float x1=(1+G)*a1[i],x2=(1+G)*a2[i],c1=sqrtf(x1*x1+b1[i]*b1[i]),c2=sqrtf(x2*x2+b2[i]*b2[i]);
  float h1=atan2f(b1[i],x1+1e-9f),h2=atan2f(b2[i],x2+1e-9f);h1=h1<0?h1+2*P:h1;h2=h2<0?h2+2*P:h2;
  float dL=L2[i]-L1[i],dC=c2-c1,dh=h2-h1;dh=dh>P?dh-2*P:dh<-P?dh+2*P:dh;dh=c1*c2<1e-12f?0:dh;float dH=2*sqrtf(c1*c2)*sinf(dh*.5f);
  float Lm=(L1[i]+L2[i])*.5f,Cm=(c1+c2)*.5f,s=h1+h2,d=fabsf(h1-h2),hm=d<=P?s*.5f:s<2*P?s*.5f+P:s*.5f-P;hm=c1*c2<1e-12f?s:hm;
  float T=1-.17f*cosf(hm-P/6)+.24f*cosf(2*hm)+.32f*cosf(3*hm+P/30)-.20f*cosf(4*hm-63*P/180);
  float q=(hm*180/P-275)*(1/25.f),t=30*P/180*expf(-q*q),C7=Cm*Cm*Cm*Cm*Cm*Cm*Cm,Rc=2*sqrtf(C7/(C7+6103515625.f)),l=(Lm-50)*(Lm-50);
  float Sl=1+.015f*l/sqrtf(20+l),Sc=1+.045f*Cm,Sh=1+.015f*Cm*T,p=dL/Sl,k=dC/Sc,h=dH/Sh,e=p*p+k*k+h*h-sinf(2*t)*Rc*k*h;
  o[i]=sqrtf(e>0?e:0);}
}
// Between the 33 steps of the full look as Studio does it (tetrahedra). In and out 0 to 1.
static void full(const float*L,float r,float g,float b,float*o){
 auto c=[](float x){return x<0?0.f:x>1?1.f:x;};float x=c(r)*32,y=c(g)*32,z=c(b)*32;int i=x<31?x:31,j=y<31?y:31,k=z<31?z:31;x-=i;y-=j;z-=k;
 const float*p=L+3*(i+33*(j+33*k));int a=3,e=99,f=3267;
 if(x<y){std::swap(x,y);std::swap(a,e);}if(y<z){std::swap(y,z);std::swap(e,f);}if(x<y){std::swap(x,y);std::swap(a,e);}
 for(int q=0;q<3;q++)o[q]=p[q]*(1-x)+p[a+q]*(x-y)+p[a+e+q]*(y-z)+p[a+e+f+q]*z;
}

// ---- blue noise by void and cluster (Ulichney), w x h, ranks 0 to w*h-1 ----
static vector<int> voidcluster(int w,int h,int seed){
 int N=w*h;float s2=2*1.5f*1.5f;vector<float> k(N),e(N,0);for(int y=0;y<h;y++)for(int x=0;x<w;x++){int dx=std::min(x,w-x),dy=std::min(y,h-y);k[y*w+x]=expf(-(dx*dx+dy*dy)/s2);}
 vector<char> on(N,0);auto put=[&](vector<float>&E,int p,float v){int px=p%w,py=p/w;for(int y=0;y<h;y++){const float*r=&k[((y-py+h)%h)*w];for(int x=0;x<w;x++)E[y*w+x]+=v*r[(x-px+w)%w];}};
 std::mt19937 g(seed);int n1=N/10;for(int n=0;n<n1;){int p=g()%N;if(!on[p]){on[p]=1;put(e,p,1);n++;}}
 auto best=[&](const vector<float>&E,const vector<char>&o,bool set){int b=-1;for(int i=0;i<N;i++)if((bool)o[i]==set&&(b<0||(set?E[i]>E[b]:E[i]<E[b])))b=i;return b;};
 for(int t=0;t<N;t++){int c=best(e,on,true);on[c]=0;put(e,c,-1);int v=best(e,on,false);on[v]=1;put(e,v,1);if(v==c)break;}
 vector<int> r(N);{auto o=on;auto E=e;for(int n=n1-1;n>=0;n--){int c=best(E,o,true);o[c]=0;put(E,c,-1);r[c]=n;}}
 for(int n=n1;n<N;n++){int v=best(e,on,false);on[v]=1;put(e,v,1);r[v]=n;}
 return r;
}
