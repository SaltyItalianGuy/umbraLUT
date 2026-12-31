// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import com.sony.scalar.graphics.OptimizedImage;
import java.nio.*;
import java.util.*;

/** Whole with the real C code (its plain part, not the ARM part) and the simulated camera, on a PC. Not part of the build, because it needs a C
    compiler for the PC: make strip.c and direct.c into one library named strip, with the jni headers of a JDK. Then run this with the
    classes of a -Simulation build and api10.jar, and java.library.path on that library. */
public class WholeTest {
 private static final int EDGE=64;
 private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 private static long look(){
    long p=PackedLut.reserve(Direct.size());ByteBuffer b=PackedLut.wrap(p,Direct.size()).order(ByteOrder.nativeOrder());Random r=new Random(3);for(int i=0;i<524288;i++)b.putInt(4*i,r.nextInt());
    byte[] n=new byte[256];for(int i=0;i<64;i++){n[i]=n[64+i]=(byte)(i*4);}for(int i=0;i<128;i++)n[128+i]=(byte)(2*i);
    int kind=Direct.lists(p,n);check(kind==15,"kind "+kind);PackedLut.keep(p,kind);return p;
 }
 /** Random bytes with an edge on both sides of the memory. What must come out is made row by row by the plain code. */
 private static void one(long lut,int w,int h,int canvas,int high,int left,int top,int offset,int memory,String refusal)throws Exception{
    String name=w+"x"+h+" in "+canvas;long home=PackedLut.reserve(memory+2*EDGE+64),at=((home+63)&~63L)+EDGE;check(home!=0,"memory");
    ByteBuffer all=PackedLut.wrap(at-EDGE,memory+2*EDGE);byte[] was=new byte[memory+2*EDGE],now=new byte[was.length];new Random(w).nextBytes(was);all.put(was);
    OptimizedImage i=new OptimizedImage();i.w=w;i.h=h;i.base=0x81234000;i.frame=new int[]{canvas,high,left,top,offset,memory};i.realAt=at;i.real=PackedLut.wrap(at,memory);
    String no="";
    try{Whole.apply(i,null,lut);}catch(java.io.IOException e){no=e.getMessage();}
    all.clear();all.get(now);
    if(refusal!=null){check(no.contains(refusal)&&Arrays.equals(was,now),name+" refused with "+no);}
    else{
       check(no.equals(""),name+" "+no);ByteBuffer row=ByteBuffer.allocateDirect(2*w);int first=EDGE+offset+top*2*canvas+2*left;
       for(int y=0;y<h;y++){int a=first+y*2*canvas;row.clear();row.put(was,a,2*w);check(Direct.tint(lut,row,2*w,2*w,y,PackedLut.kind(lut),false),"tint");row.clear();row.get(was,a,2*w);}
       // Every row once, and not a byte beside them.
       for(int k=0;k<was.length;k++)if(was[k]!=now[k])throw new AssertionError(name+" byte "+(k-EDGE)+" of "+memory);
    }
    PackedLut.drop(home);System.out.println(name+(refusal==null?" right":" refused: "+no));
 }
 public static void main(String[] a)throws Exception{
    long lut=look();final int M=50331648;
    one(lut,6000,4000,6064,4000,0,0,0,M,null);
    one(lut,5472,3648,5536,3648,0,0,0,M,null);
    one(lut,4240,2832,4304,2832,0,0,0,25165824,null);
    one(lut,3936,2624,4016,2624,0,0,0,M,null);
    one(lut,3936,2624,4016,2700,8,20,1024,M,null);
    one(lut,5456,3632,5456,3632,0,0,0,2*5456*3632,null);
    one(lut,6144,4096,6144,4096,0,0,0,M,null);
    // More memory than may be opened, but the picture itself fits.
    one(lut,5456,3632,5504,3632,0,0,0,67108864,null);
    for(int h:new int[]{1,7,31,33,1001})one(lut,644,h,672,h,0,0,0,2*672*h,null);
    one(lut,7360,4912,7424,4912,0,0,0,75497472,"Too wide");
    one(lut,6000,4000,6064,4000,0,0,0,40000000,"does not fit");
    one(lut,642,8,672,8,0,0,0,2*672*8,"multiple of 4");
    System.out.println("PASS whole photos");
 }
}
