// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

/** A photo with its look as DNG: 11 bits per pixel as they are, without Sony's compression. The numbers for the colours are those that
    darktable uses for the RAWs of this camera. */
final class Dng {
 static final int W=6048,H=4024,ROW=W*11/8,DATA=ROW*H,WIDE=6022;
 private static final int SHORT=3,LONG=4;
 /** Sony's steps are not even. This says how much light each of the 2048 stands for. */
 static int[] steps(){
    int[] knee={0,2000,2600,3225,3525,4095},c=new int[4096],r=new int[2048];
    for(int i=0;i<5;i++)for(int j=knee[i]+1;j<=knee[i+1];j++)c[j]=c[j-1]+(1<<i);
    for(int i=0;i<2048;i++)r[i]=c[2*i];return r;
 }
 private static byte[] le(int size,int... v){byte[] b=new byte[size*v.length];for(int i=0;i<v.length;i++)for(int k=0;k<size;k++)b[size*i+k]=(byte)(v[i]>>>8*k);return b;}
 private static Object[] tag(int type,int count,byte[] b){return new Object[]{type,count,b};}
 private static Object[] text(String s)throws IOException{byte[] b=(s+"\0").getBytes("US-ASCII");return tag(2,b.length,b);}
 private static int block(TreeMap<Integer,Object[]> d,byte[] out,int at)throws IOException{
    int more=at+2+12*d.size()+4,p=at;byte[] x=le(2,d.size());System.arraycopy(x,0,out,p,2);p+=2;
    for(Map.Entry<Integer,Object[]> e:d.entrySet()){
       byte[] b=(byte[])e.getValue()[2];System.arraycopy(le(2,e.getKey(),(Integer)e.getValue()[0]),0,out,p,4);System.arraycopy(le(4,(Integer)e.getValue()[1]),0,out,p+4,4);
       if(b.length<=4)System.arraycopy(b,0,out,p+8,b.length);
       else{if(more+b.length>out.length)throw new IOException("DNG front too long");System.arraycopy(le(4,more),0,out,p+8,4);System.arraycopy(b,0,out,more,b.length);more+=b.length+(b.length&1);}
       p+=12;
    }
    return more;
 }
 /** Everything before the pixels. balance: red, green, blue as in the RAW. */
 static byte[] front(int[] balance,TreeMap<Integer,Object[]> main,TreeMap<Integer,Object[]> exposure)throws IOException{
    byte[] o=new byte[8192];System.arraycopy(new byte[]{'I','I',42,0,8,0,0,0},0,o,0,8);
    TreeMap<Integer,Object[]> d=new TreeMap<Integer,Object[]>(main);
    d.put(254,tag(LONG,1,le(4,0)));d.put(256,tag(LONG,1,le(4,W)));d.put(257,tag(LONG,1,le(4,H)));d.put(258,tag(SHORT,1,le(2,11)));d.put(259,tag(SHORT,1,le(2,1)));
    d.put(262,tag(SHORT,1,le(2,32803)));d.put(271,text("SONY"));d.put(272,text("ILCE-7"));d.put(273,tag(LONG,1,le(4,o.length)));d.put(277,tag(SHORT,1,le(2,1)));
    d.put(278,tag(LONG,1,le(4,H)));d.put(279,tag(LONG,1,le(4,DATA)));d.put(284,tag(SHORT,1,le(2,1)));d.put(305,text("umbraLUT"));
    d.put(33421,tag(SHORT,2,le(2,2,2)));d.put(33422,tag(1,4,new byte[]{0,1,1,2}));d.put(34665,tag(LONG,1,le(4,0)));
    d.put(50706,tag(1,4,new byte[]{1,4,0,0}));d.put(50707,tag(1,4,new byte[]{1,1,0,0}));d.put(50708,text("Sony ILCE-7"));
    d.put(50712,tag(SHORT,2048,le(2,steps())));d.put(50714,tag(SHORT,1,le(2,512)));d.put(50717,tag(SHORT,1,le(2,15360)));
    d.put(50719,tag(LONG,2,le(4,0,0)));d.put(50720,tag(LONG,2,le(4,WIDE,H)));
    int[] m={5271,-712,-347,-6153,13653,2763,-1601,2366,7242},q=new int[18];for(int i=0;i<9;i++){q[2*i]=m[i];q[2*i+1]=10000;}
    d.put(50721,tag(10,9,le(4,q)));d.put(50728,tag(5,3,le(4,1024,balance[0],1,1,1024,balance[2])));d.put(50778,tag(SHORT,1,le(2,21)));
    int next=block(d,o,8);d.put(34665,tag(LONG,1,le(4,next)));block(d,o,8);block(exposure,o,next);return o;
 }
}
