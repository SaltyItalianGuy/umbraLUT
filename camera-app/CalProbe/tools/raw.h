// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// RAW-LUT route: Sony's compressed blocks, two neighbouring groups share one change, table steps at any place of 0 to 2047.
#include "sim.h"
extern "C"{
#include "camera code/rawlook.h"
#include "camera code/rawtab.h"
}
enum{RW=128,RH=64,GW=RW/2,GH=RH/2,CELLS=GW*GH};
static float RC[2048],MDT[9];
// The camera's formula for one colour of the sensor (rawtab.h), without its rounding. k: sensor steps, may lie between two.
static void change(const float*a,const float*L,const float*w,const float*k,float*out,int*code=0){
 const float*c=a,*t=c+2048,*ti=t+897,*M=ti+4097,*N=M+9;float q[3],mm[3],m[3],u[3],top=0,o[3];
 for(int i=0;i<3;i++){int j=std::min(2046,(int)k[i]);q[i]=c[j]+(c[j+1]-c[j])*(k[i]-j);}
 float x[3]={q[0]*w[0],q[1],q[2]*w[2]},most=std::max(q[0],std::max(q[1],q[2]));
 for(int i=0;i<3;i++){mm[i]=M[3*i]*x[0]+M[3*i+1]*x[1]+M[3*i+2]*x[2];m[i]=mm[i]<1e-6f?1e-6f:mm[i];if(m[i]>top)top=m[i];}
 float s=top>.3f?.3f/top:1,p[3];int n[3];for(int i=0;i<3;i++){u[i]=tab_t(t,m[i]*s);p[i]=u[i]*32;n[i]=(int)p[i];if(n[i]>31)n[i]=31;p[i]-=n[i];}
 const float*e=L+3*(n[0]+33*(n[1]+33*n[2]));float f=1-tab_s(.25f,.8f,most);
 for(int i=0;i<3;i++){
  #define E3(r,g,b) e[3*((r)+33*(g)+1089*(b))+i]
  #define X3(g,b) (E3(0,g,b)+(E3(1,g,b)-E3(0,g,b))*p[0])
  float y0=X3(0,0)+(X3(1,0)-X3(0,0))*p[1],y1=X3(0,1)+(X3(1,1)-X3(0,1))*p[1],z=tab_i(ti,y0+(y1-y0)*p[2]),old=tab_i(ti,u[i]),d=z/(old>1e-6f?old:1e-6f);
  if(d<.05f)d=.05f;if(d>8)d=8;float low=mm[i]+z-old,high=m[i]*(1+(d-1)*f),h=tab_s(.004f,.02f,m[i]);o[i]=low+(high-low)*h;}
 for(int i=0;i<3;i++){float y=(N[3*i]*o[0]+N[3*i+1]*o[1]+N[3*i+2]*o[2])/w[i];float v;if(!(y>c[0]))v=0;else if(y>=c[2047])v=2047;else{int l=std::upper_bound(c,c+2048,y)-c-1;v=l+(y-c[l])/(c[l+1]-c[l]);}if(code){int g=tab_code(c,y)*4;code[i]=g;}out[i]=v-k[i];}
}
// As the table stores it: whole steps, green in twos
static inline void stored(const int*code,const int*at64,int*o){int g[3];for(int i=0;i<3;i++)g[i]=code[i]-at64[i];o[0]=tab_lim(tab_round(g[0]>>2),1024);o[1]=tab_lim(tab_round(g[1]>>3),512)*2;o[2]=tab_lim(tab_round(g[2]>>2),1024);}
static inline void stored(const float*c,int*o){int r=tab_lim(lrintf(c[0]),1024),g=tab_lim(lrintf(c[1]*.5f),512)*2,b=tab_lim(lrintf(c[2]),1024);o[0]=r;o[1]=g;o[2]=b;}
struct Place{int16_t lo[2048],hi[2048];uint8_t f[2048];};
static Place place(const Axis&n){Place p;int m=n.size();for(int x=0,i=0;x<2048;x++){while(i<m-1&&n[i+1]<=x)i++;
 if(x<=n[0]||i==m-1){p.lo[x]=p.hi[x]=x<=n[0]?n[0]:n[i];p.f[x]=0;}else{int w=n[i+1]-n[i],f=(32*(x-n[i])*2+w)/(2*w);if(f==32)p.lo[x]=p.hi[x]=n[i+1],p.f[x]=0;else p.lo[x]=n[i],p.hi[x]=f?n[i+1]:n[i],p.f[x]=f;}}return p;}
struct Crop{int16_t r[CELLS],g[CELLS],h[CELLS],b[CELLS];float w[3];};
static Crop crop_of(const int16_t*s,float wr,float wb){Crop c;c.w[0]=wr;c.w[1]=1;c.w[2]=wb;for(int y=0;y<GH;y++)for(int x=0;x<GW;x++){int i=y*GW+x;c.r[i]=s[2*y*RW+2*x];c.g[i]=s[2*y*RW+2*x+1];c.h[i]=s[(2*y+1)*RW+2*x];c.b[i]=s[(2*y+1)*RW+2*x+1];}return c;}
static inline void mean2(const Crop&c,int i,int*q){q[0]=(c.r[i]+c.r[i+1])>>1;q[1]=(((c.g[i]+c.h[i])>>1)+((c.g[i+1]+c.h[i+1])>>1))>>1;q[2]=(c.b[i]+c.b[i+1])>>1;}
static void repack(Crop&o){for(int16_t*p:{o.r,o.g,o.h,o.b})for(int i=0;i<CELLS;i+=16){uint32_t z[4];raw_close(z,p+i);raw_open(z,p+i);}}
struct Model{const float*front,*cube;string name;float legacy=0;};
// levels: pattern of 0 to 31 per pair of groups
static void apply(const Model&m,const Place*P,const uint8_t*D,const Crop&c,Crop&o){
 o=c;uint64_t key[512];int16_t val[512][3];memset(key,255,sizeof key);
 for(int i=0;i<CELLS;i+=2){int y=i/GW,x=i%GW,k=D[(y&63)*64+(x&63)],q[3],n[3];mean2(c,i,q);for(int j=0;j<3;j++)n[j]=k+P[j].f[q[j]]>31?P[j].hi[q[j]]:P[j].lo[q[j]];
  uint64_t id=(uint64_t)n[0]<<22|n[1]<<11|n[2];int h=(id*0x9E3779B97F4A7C15ull)>>55;
  if(key[h]!=id){float a[3],v[3]={(float)n[0],(float)n[1],(float)n[2]};int s[3],e[3],at[3];for(int j=0;j<3;j++){at[j]=m.legacy?n[j]/32*2047:n[j]*64;if(m.legacy)v[j]*=m.legacy;}change(m.front,m.cube,c.w,v,a,e);stored(e,at,s);key[h]=id;for(int j=0;j<3;j++)val[h][j]=s[j];}
  for(int e=i;e<i+2;e++){o.r[e]=raw_cut(c.r[e]+val[h][0]);o.g[e]=raw_cut(c.g[e]+val[h][1]);o.h[e]=raw_cut(c.h[e]+val[h][1]);o.b[e]=raw_cut(c.b[e]+val[h][2]);}}
 repack(o);
}
// ---- score: every group of four sensor points developed the way darktable does (matrix and sRGB), against the look on each group itself ----
enum{RB=2,RBN=CELLS/4};
struct Ref{float L[CELLS],A[CELLS],B[CELLS],bL[RBN],bA[RBN],bB[RBN];};
static void develop(const float*r,const float*g,const float*b,const float*w,Ref&o){
 alignas(64) float x[CELLS],y[CELLS],z[CELLS];
 #pragma omp simd
 for(int i=0;i<CELLS;i++){float R=r[i]*w[0],G=g[i],B=b[i]*w[2],X=MDT[0]*R+MDT[1]*G+MDT[2]*B,Y=MDT[3]*R+MDT[4]*G+MDT[5]*B,Z=MDT[6]*R+MDT[7]*G+MDT[8]*B;x[i]=X<0?0:X>1?1:X;y[i]=Y<0?0:Y>1?1:Y;z[i]=Z<0?0:Z>1?1:Z;}
 lab(x,y,z,o.L,o.A,o.B,CELLS);float q[3][RBN];float*s[3]={x,y,z};
 for(int k=0;k<3;k++){float*p=s[k];
  #pragma omp simd
  for(int i=0;i<CELLS;i++)p[i]=enc1(p[i]);
  for(int Y=0;Y<GH/2;Y++)for(int X=0;X<GW/2;X++)q[k][Y*GW/2+X]=(p[2*Y*GW+2*X]+p[2*Y*GW+2*X+1]+p[(2*Y+1)*GW+2*X]+p[(2*Y+1)*GW+2*X+1])*.25f;
  #pragma omp simd
  for(int i=0;i<RBN;i++)q[k][i]=lin1(q[k][i]);}
 lab(q[0],q[1],q[2],o.bL,o.bA,o.bB,RBN);
}
static float light(float k){k=k<0?0:k>2047?2047:k;int j=std::min(2046,(int)k);return RC[j]+(RC[j+1]-RC[j])*(k-j);}
static Ref reference(const Model&m,const Crop&c){
 float r[CELLS],g[CELLS],b[CELLS];for(int i=0;i<CELLS;i++){float k[3]={(float)c.r[i],(c.g[i]+c.h[i])*.5f,(float)c.b[i]},a[3];change(m.front,m.cube,c.w,k,a);r[i]=light(c.r[i]+a[0]);g[i]=(light(c.g[i]+a[1])+light(c.h[i]+a[1]))*.5f;b[i]=light(c.b[i]+a[2]);}
 Ref o;develop(r,g,b,c.w,o);return o;
}
// The best a table can do: the change of each pair of groups worked out for exactly that colour, then packed by Sony's method
static void exact(const Model&m,const Crop&c,Crop&o){o=c;for(int i=0;i<CELLS;i+=2){int q[3],s[3];mean2(c,i,q);float k[3]={(float)q[0],(float)q[1],(float)q[2]},a[3];change(m.front,m.cube,c.w,k,a);stored(a,s);for(int e=i;e<i+2;e++){o.r[e]=raw_cut(c.r[e]+s[0]);o.g[e]=raw_cut(c.g[e]+s[1]);o.h[e]=raw_cut(c.h[e]+s[1]);o.b[e]=raw_cut(c.b[e]+s[2]);}}repack(o);}
struct Score{float px,pa;};
static Score score(const Ref&R,const Crop&c,float*all=0,float*allp=0){
 float r[CELLS],g[CELLS],b[CELLS],e[CELLS];for(int i=0;i<CELLS;i++){r[i]=RC[c.r[i]];g[i]=(RC[c.g[i]]+RC[c.h[i]])*.5f;b[i]=RC[c.b[i]];}Ref o;develop(r,g,b,c.w,o);
 Score s={0,0};de2000(R.L,R.A,R.B,o.L,o.A,o.B,e,CELLS);for(float x:e)s.px+=x;s.px/=CELLS;if(all)memcpy(all,e,sizeof e);de2000(R.bL,R.bA,R.bB,o.bL,o.bA,o.bB,e,RBN);for(int i=0;i<RBN;i++)s.pa+=e[i];s.pa/=RBN;if(allp)memcpy(allp,e,RBN*4);return s;
}
static Axis even(int n=64){Axis a(n);for(int i=0;i<n;i++)a[i]=i*2048/n;return a;}
static Axis handRB(double k=.3){Axis a;for(int i=0;i<64;i++){double t=i/64.;a.push_back(lrint(2048*t*(k+(1-k)*t)));}return a;}
static vector<uint8_t> blue32(){auto v=voidcluster(64,64,1);vector<uint8_t> d(4096);for(int i=0;i<4096;i++)d[i]=v[i]>>7;return d;}
static void raw_init(){auto f=file<float>("work/front_dt.bin");memcpy(RC,f.data(),8192);memcpy(MDT,&f[7042],36);}
static vector<Crop> crops_of(const string&n){auto s=file<int16_t>("work/raw_"+n+".bin");auto w=file<float>("work/raw_"+n+"_wb.bin");vector<Crop> v;for(size_t i=0;i*2<w.size();i++)v.push_back(crop_of(&s[i*RW*RH],w[2*i],w[2*i+1]));return v;}
// Soft fields over all colours and brightnesses, as the sensor would give them, with noise
static vector<Crop> fields(int n,int seed){
 double M[9],I[9];for(int i=0;i<9;i++)M[i]=MDT[i];double d=M[0]*(M[4]*M[8]-M[5]*M[7])-M[1]*(M[3]*M[8]-M[5]*M[6])+M[2]*(M[3]*M[7]-M[4]*M[6]);
 for(int i=0;i<3;i++)for(int j=0;j<3;j++){int a=(j+1)%3,b=(j+2)%3,c=(i+1)%3,e=(i+2)%3;I[i*3+j]=(M[a*3+c]*M[b*3+e]-M[a*3+e]*M[b*3+c])/d;}
 std::mt19937 g(seed);std::uniform_real_distribution<float> u(0,1);std::normal_distribution<float> z(0,1);const float W[4][2]={{1.75,2.09},{2.17,1.56},{2.5,1.46},{1.89,1.83}};vector<Crop> v;
 for(int c=0;c<n;c++){Crop q;const float*w=W[c&3];q.w[0]=w[0];q.w[1]=1;q.w[2]=w[1];float m[3]={u(g),u(g),u(g)},k[4][3];if(c%3==2)for(float&x:m)x=x<.4f?0:x>.6f?1:x;for(auto&t:k)for(int j=0;j<3;j++)t[j]=std::min(1.f,std::max(0.f,m[j]+.35f*(u(g)-.5f)));
  for(int i=0;i<CELLS;i++){float X=(i%GW)/(GW-1.f),Y=(i/GW)/(GH-1.f),l[3],s[3];for(int j=0;j<3;j++)l[j]=lin1((k[0][j]*(1-X)+k[1][j]*X)*(1-Y)+(k[2][j]*(1-X)+k[3][j]*X)*Y);
   for(int j=0;j<3;j++)s[j]=(I[3*j]*l[0]+I[3*j+1]*l[1]+I[3*j+2]*l[2])/q.w[j];
   auto code=[&](float y){y+=z(g)*sqrtf(1e-6f+4e-5f*std::max(0.f,y));int t=std::upper_bound(RC,RC+2048,y)-RC;return (int16_t)std::min(2047,std::max(0,t));};
   q.r[i]=code(s[0]);q.g[i]=code(s[1]);q.h[i]=code(s[1]);q.b[i]=code(s[2]);}
  v.push_back(q);}
 return v;
}
