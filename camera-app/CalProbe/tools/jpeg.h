// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// JPEG route: U Y0 V Y1 bytes, table steps at any place, dither, Sony's own JPEG compression.
#include "sim.h"
extern "C"{
#include "camera code/direct.h"
}
enum{S=128,PX=S*S,PAIRS=S*S/2};
struct Look{string name;const float*cube;vector<int8_t> d;int8_t at(int u,int v,int y,int k)const{return d[(((u<<16)|(v<<8)|y)<<2)+k];}};
// What the table would hold if it had a step at every one of the 256 x 256 x 256 values: dU, dV, dY.
static Look look_of(const string&n,const float*c){
 Look l;l.name=n;l.cube=c;l.d.resize(4<<24);
 #pragma omp parallel for schedule(dynamic)
 for(int u=0;u<256;u++)for(int v=0;v<256;v++)for(int y=0;y<256;y++){
  float U=u-128,V=v-128,o[3];full(c,(y+1.402f*V)/255,(y-.344136f*U-.714136f*V)/255,(y+1.772f*U)/255,o);for(float&x:o)x=(x<0?0:x>1?1:x)*255;
  float Y=.299f*o[0]+.587f*o[1]+.114f*o[2];int q[3]={(int)lrintf((o[2]-Y)/1.772f-U),(int)lrintf((o[0]-Y)/1.402f-V),(int)lrintf(Y-y)};
  for(int k=0;k<3;k++)l.d[(((u<<16)|(v<<8)|y)<<2)+k]=q[k]<-128?-128:q[k]>127?127:q[k];}
 return l;
}
// Dither: 0 to 15 for U, Y0, V, Y1 in a tile of 64 pairs x 64 rows
typedef vector<std::array<uint8_t,4>> Dither;
static int TURNS=1;   // halves rounded up and down in turn, as in the newer loops
static Dither dither(const string&n){
 Dither d(4096);TURNS=n!="today";
 if(n=="today"){for(int i=0;i<4096;i++){uint32_t t=DITHER[i>>6&3][i&3];for(int k=0;k<4;k++)d[i][k]=(t>>(8*k)&3)*4+2;}return d;}
 if(n=="alder"){for(int i=0;i<4096;i++){uint32_t t=IRREGULAR16[i>>6][i&63];d[i]={uint8_t(t&15),uint8_t(t>>8&15),uint8_t(t>>16&15),uint8_t(t>>24)};}return d;}
 if(n=="blue4"){d=dither("blue");for(auto&x:d)for(int k=0;k<4;k++)x[k]=(x[k]>>2)*4+2;return d;}   // the same pattern with 4 strengths instead of 16
 if(n=="none"){for(auto&x:d)x={8,8,8,8};return d;}
 static std::map<string,vector<int>> keep;auto vc=[&](int w,int s){string k=std::to_string(w)+"_"+std::to_string(s);if(!keep.count(k))keep[k]=voidcluster(w,64,s);return keep[k];};
 auto a=vc(64,1);
 if(n=="blue"){auto v=vc(64,2),y=vc(128,3);for(int i=0;i<4096;i++){int r=i>>6,x=i&63;d[i]={uint8_t(a[i]>>8),uint8_t(y[r*128+2*x]>>9),uint8_t(v[i]>>8),uint8_t(y[r*128+2*x+1]>>9)};}}
 else for(int i=0;i<4096;i++){uint8_t p=a[i]>>8,q=n=="opposite"?15-p:p;d[i]={p,p,p,q};if(n=="shared+Y"){auto&y=keep["Y"];if(y.empty())y=voidcluster(128,64,3);int r=i>>6,x=i&63;d[i]={uint8_t(y[r*128+2*x]>>9),uint8_t(y[r*128+2*x]>>9),uint8_t(y[r*128+2*x]>>9),uint8_t(y[r*128+2*x+1]>>9)};}}
 return d;
}
// For each value the step below, the step above, and how many of the 16 dither values pick the one above.
struct Place{uint8_t lo[256],hi[256],f[256];};
static Place place(const Axis&n){
 Place p;int m=n.size();for(int x=0,i=0;x<256;x++){while(i<m-1&&n[i+1]<=x)i++;
  if(x<=n[0]){p.lo[x]=p.hi[x]=n[0];p.f[x]=0;}else if(i==m-1){p.lo[x]=p.hi[x]=n[i];p.f[x]=0;}
  else{int w=n[i+1]-n[i],f=(16*(x-n[i])*2+w)/(2*w);if(f==16)f=0,p.lo[x]=p.hi[x]=n[i+1];else p.lo[x]=n[i],p.hi[x]=f?n[i+1]:n[i];p.f[x]=f;}}
 return p;
}
static inline uint8_t cut(int x){return x<0?0:x>255?255:x;}
static void apply(const Look&l,const Place*p,const Dither&D,const uint8_t*in,uint8_t*out){
 const int8_t*d=l.d.data();
 for(int i=0;i<PAIRS;i++){
  const uint8_t*w=in+4*i;int row=i/(S/2),x=i%(S/2);const auto&t=D[(row&63)<<6|(x&63)];
  #define PICK(q,v,h) (t[h]+p[q].f[v]>15?p[q].hi[v]:p[q].lo[v])
  int u=PICK(0,w[0],0),v=PICK(1,w[2],2),y0=PICK(2,w[1],1),y1=PICK(2,w[3],3),b=u<<16|v<<8;const int8_t*a=d+((b|y0)<<2),*c=d+((b|y1)<<2);int up=(row+x)&TURNS;
  // pairs of offsets are halved up and down in turn, on inverted values as in the camera
  auto half=[&](int A,int C){int e=~A+up;e=e>127?127:e;return ~((e+~C)>>1);};
  out[4*i]=cut(w[0]+half(a[0],c[0]));out[4*i+2]=cut(w[2]+half(a[1],c[1]));out[4*i+1]=cut(w[1]+a[2]);out[4*i+3]=cut(w[3]+c[2]);}
}
// ---- Sony's JPEG: 4:2:2, the tables from a photo of the a7 ----
static float COS[64],QT[2][64];
static void jpeg_init(const vector<float>&q){for(int k=0;k<8;k++)for(int x=0;x<8;x++)COS[k*8+x]=(k?.5f:.35355339f)*cosf((2*x+1)*k*3.14159265f/16);memcpy(QT,q.data(),sizeof QT);for(int i=0;i<256;i++)LIN[i]=lin1(i/255.f);}
static void squeeze(float*p,int w,int h,const float*q){
 for(int Y=0;Y<h;Y+=8)for(int X=0;X<w;X+=8){
  float a[64],t[64]={},c[64]={};for(int y=0;y<8;y++)for(int x=0;x<8;x++)a[y*8+x]=p[(Y+y)*w+X+x]-128;
  for(int k=0;k<8;k++)for(int y=0;y<8;y++)for(int x=0;x<8;x++)t[k*8+x]+=COS[k*8+y]*a[y*8+x];
  for(int y=0;y<8;y++)for(int x=0;x<8;x++){float z=t[y*8+x];for(int k=0;k<8;k++)c[y*8+k]+=z*COS[k*8+x];}
  for(int i=0;i<64;i++)c[i]=nearbyintf(c[i]/q[i])*q[i];
  memset(t,0,sizeof t);memset(a,0,sizeof a);
  for(int y=0;y<8;y++)for(int k=0;k<8;k++){float z=COS[k*8+y];for(int x=0;x<8;x++)t[y*8+x]+=z*c[k*8+x];}
  for(int y=0;y<8;y++)for(int k=0;k<8;k++){float z=t[y*8+k];for(int x=0;x<8;x++)a[y*8+x]+=z*COS[k*8+x];}
  for(int y=0;y<8;y++)for(int x=0;x<8;x++){float v=nearbyintf(a[y*8+x]+128);p[(Y+y)*w+X+x]=v<0?0:v>255?255:v;}}
}
static void planes(const uint8_t*w,float*Y,float*U,float*V,bool jpg){
 for(int i=0;i<PAIRS;i++){U[i]=w[4*i];Y[2*i]=w[4*i+1];V[i]=w[4*i+2];Y[2*i+1]=w[4*i+3];}
 if(jpg){squeeze(Y,S,S,QT[0]);squeeze(U,S/2,S,QT[1]);squeeze(V,S/2,S,QT[1]);}
}
enum{BL=4,BN=PX/(BL*BL)};
struct Ref{vector<float> L,A,B,bL,bA,bB;};
static void box(const float*p,float*o){for(int y=0;y<S/BL;y++)for(int x=0;x<S/BL;x++){float s=0;for(int j=0;j<BL;j++)for(int i=0;i<BL;i++)s+=p[(y*BL+j)*S+x*BL+i];o[y*(S/BL)+x]=s/(BL*BL);}}
static void patches(const float*r,const float*g,const float*b,float*L,float*A,float*B){float q[3][BN];const float*s[3]={r,g,b};for(int k=0;k<3;k++){box(s[k],q[k]);
 #pragma omp simd
 for(int i=0;i<BN;i++)q[k][i]=lin1(q[k][i]);}
 lab(q[0],q[1],q[2],L,A,B,BN);}
static Ref reference(const Look&l,const uint8_t*w){
 Ref R;for(auto v:{&R.L,&R.A,&R.B})v->resize(PX);for(auto v:{&R.bL,&R.bA,&R.bB})v->resize(BN);vector<float> r(PX),g(PX),b(PX),R1(PX),G1(PX),B1(PX);
 for(int i=0;i<PX;i++){const uint8_t*p=w+4*(i/2);float U=p[0]-128,V=p[2]-128,y=p[1+2*(i&1)],o[3];full(l.cube,(y+1.402f*V)/255,(y-.344136f*U-.714136f*V)/255,(y+1.772f*U)/255,o);
  for(float&x:o)x=x<0?0:x>1?1:x;r[i]=o[0];g[i]=o[1];b[i]=o[2];R1[i]=lin1(o[0]);G1[i]=lin1(o[1]);B1[i]=lin1(o[2]);}
 lab(R1.data(),G1.data(),B1.data(),R.L.data(),R.A.data(),R.B.data(),PX);patches(r.data(),g.data(),b.data(),R.bL.data(),R.bA.data(),R.bB.data());return R;
}
struct Score{float px,pa;};
// px: mean colour difference per pixel, pa: of 4 x 4 pixel means. all: every pixel's difference, for the tables of results.
static Score score(const Ref&R,const uint8_t*w,bool jpg,float*all=0,float*allp=0){
 alignas(64) float Y[PX],U[PAIRS],V[PAIRS],r[PX],g[PX],b[PX],lr[PX],lg[PX],lb[PX],L[PX],A[PX],B[PX],e[PX];
 planes(w,Y,U,V,jpg);
 #pragma omp simd
 for(int i=0;i<PX;i++){float u=U[i>>1]-128,v=V[i>>1]-128,a=nearbyintf(Y[i]+1.402f*v),c=nearbyintf(Y[i]-.344136f*u-.714136f*v),d=nearbyintf(Y[i]+1.772f*u);
  a=a<0?0:a>255?255:a;c=c<0?0:c>255?255:c;d=d<0?0:d>255?255:d;r[i]=a*(1/255.f);g[i]=c*(1/255.f);b[i]=d*(1/255.f);lr[i]=LIN[(int)a];lg[i]=LIN[(int)c];lb[i]=LIN[(int)d];}
 lab(lr,lg,lb,L,A,B,PX);de2000(R.L.data(),R.A.data(),R.B.data(),L,A,B,e,PX);Score s={0,0};for(int i=0;i<PX;i++)s.px+=e[i];s.px/=PX;if(all)memcpy(all,e,sizeof e);
 patches(r,g,b,L,A,B);de2000(R.bL.data(),R.bA.data(),R.bB.data(),L,A,B,e,BN);for(int i=0;i<BN;i++)s.pa+=e[i];s.pa/=BN;if(allp)memcpy(allp,e,BN*4);return s;
}
// The full look without any table, only rounded to whole values: the best any table can do.
static void exact(const Look&l,const uint8_t*w,uint8_t*o){
 for(int i=0;i<PAIRS;i++){const uint8_t*p=w+4*i;float U=p[0]-128,V=p[2]-128,su=0,sv=0,yy[2];for(int k=0;k<2;k++){float y=p[1+2*k],c[3];full(l.cube,(y+1.402f*V)/255,(y-.344136f*U-.714136f*V)/255,(y+1.772f*U)/255,c);for(float&x:c)x=(x<0?0:x>1?1:x)*255;yy[k]=.299f*c[0]+.587f*c[1]+.114f*c[2];su+=(c[2]-yy[k])/1.772f;sv+=(c[0]-yy[k])/1.402f;}
  o[4*i]=cut(lrintf(128+su/2));o[4*i+2]=cut(lrintf(128+sv/2));o[4*i+1]=cut(lrintf(yy[0]));o[4*i+3]=cut(lrintf(yy[1]));}
}
// Soft colour fields that cover all colours a photo could hold, with a little sensor noise.
static vector<uint8_t> fields(int n,int seed){
 vector<uint8_t> o(n*PAIRS*4);std::mt19937 g(seed);std::uniform_real_distribution<float> u(0,1);std::normal_distribution<float> z(0,.7f);
 for(int c=0;c<n;c++){float k[4][3];float m[3]={u(g),u(g),u(g)};if(c%3==2)for(float&x:m)x=x<.4f?0:x>.6f?1:x;for(auto&q:k)for(int j=0;j<3;j++)q[j]=255*std::min(1.f,std::max(0.f,m[j]+.35f*(u(g)-.5f)));
  for(int i=0;i<PAIRS;i++){float Y=(i/(S/2))/(S-1.f),yy[2],U=0,V=0;for(int h=0;h<2;h++){float X=(2*(i%(S/2))+h)/(S-1.f),q[3];for(int j=0;j<3;j++)q[j]=(k[0][j]*(1-X)+k[1][j]*X)*(1-Y)+(k[2][j]*(1-X)+k[3][j]*X)*Y;yy[h]=.299f*q[0]+.587f*q[1]+.114f*q[2];U+=(q[2]-yy[h])/3.544f;V+=(q[0]-yy[h])/2.804f;}
   uint8_t*w=&o[(c*PAIRS+i)*4];w[0]=cut(lrintf(128+U+.7f*z(g)));w[2]=cut(lrintf(128+V+.7f*z(g)));w[1]=cut(lrintf(yy[0]+z(g)));w[3]=cut(lrintf(yy[1]+z(g)));}}
 return o;
}
static Axis even(int n,int top=256){Axis a(n);for(int i=0;i<n;i++)a[i]=i*top/n;return a;}
// Document A, section 3, "centre-0.7-2"
static Axis hand(){Axis a;for(int i=0;i<64;i++){double t=(4*i-128)/128.;a.push_back(std::min(255,(int)lrint(128+128*t*(.3+.7*fabs(t)))));}return a;}
