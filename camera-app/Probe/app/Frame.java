// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import java.io.IOException;
import java.lang.reflect.Method;

/** What a developed picture says about its own memory. Two bytes a pixel, U Y V Y. Nothing in here fits only one camera. */
final class Frame {
 /** What direct.c takes at most: bytes in a row, bytes of a picture. */
 static final int ROW=12288,MOST=50331648;
 private static final String[] KEYS={"image-target-width","image-target-height","image-canvas-width","image-canvas-height","image-target-x-offset","image-target-y-offset","image-data-offset","memory-size","memory-address"};
 final int width,height,canvas,canvasHigh,left,top,offset,memory,address;
 /** In the order of KEYS. */
 Frame(int... n){width=n[0];height=n[1];canvas=n[2];canvasHigh=n[3];left=n[4];top=n[5];offset=n[6];memory=n[7];address=n[8];}
 static Frame read(Object dsp,Object image)throws Exception{
    Method get=Shooter.cls(Shooter.HW+"DSP").getMethod("getPropertyAsInt",Shooter.cls(Shooter.HW+"DeviceMemory"),String.class);
    int[] n=new int[KEYS.length];for(int i=0;i<n.length;i++)n[i]=(Integer)get.invoke(dsp,image,KEYS[i]);
    return new Frame(n);
 }
 private static void need(boolean ok,String why)throws IOException{if(!ok)throw new IOException(why);}
 long line(){return 2L*width;}
 long step(){return 2L*canvas;}
 long first(){return offset+top*step()+2L*left;}
 private long end(){return first()+(height-1)*step()+line();}
 /** Throws when the numbers don't fit together. w and h: what the picture says to everyone. */
 void check(int w,int h)throws IOException{
    need(width>0&&height>0&&width==w&&height==h,"Picture is "+w+"x"+h+", its memory says "+width+"x"+height);
    need((width&3)==0,"Width is no multiple of 4");
    need(left>=0&&top>=0&&offset>=0&&(left&1)==0,"Place of the picture");
    need(canvas>=(long)left+width&&canvasHigh>=(long)top+height,"Picture larger than its canvas");
    need((step()&7)==0&&(first()&7)==0,"Rows do not start at a multiple of 8");
    need(memory>0&&end()<=memory,"Picture does not fit in its memory");
    long a=address&0xffffffffL;need(a!=0&&(a&7)==0&&a+memory<=1L<<32,"Address");
 }
 /** Throws when the picture is sound, but too large for direct.c. */
 void fits()throws IOException{
    need(line()<=ROW,"Too wide: "+width+" pixels, at most "+ROW/2);
    need(end()<=MOST,"Too large: "+end()+" bytes, at most "+MOST);
 }
 /** What to open: all of its memory as on the a7, or only as far as the picture goes when that is more than direct.c takes. */
 int bytes(){return memory<=MOST?memory:(int)((end()+4095)&~4095L);}
 public boolean equals(Object x){
    if(!(x instanceof Frame))return false;Frame f=(Frame)x;
    return width==f.width&&height==f.height&&canvas==f.canvas&&canvasHigh==f.canvasHigh&&left==f.left&&top==f.top&&offset==f.offset&&memory==f.memory&&address==f.address;
 }
 public int hashCode(){return address^width*31+height;}
 public String toString(){return width+"x"+height+" canvas="+canvas+"x"+canvasHigh+" at="+left+","+top+" offset="+offset+" memory="+memory;}
}