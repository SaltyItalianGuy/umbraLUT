// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import java.io.*;
import java.nio.*;
import java.util.Locale;
import java.util.zip.CRC32;

/** A finished picture for the look menu, made by Umbra Studio: ALDER/SAMPLE/BEFORE.SMP without a look, and one per look, named
    after the check value of its .ALT file. All numbers are little endian.
      0  "SMP1"   4 u16 width   6 u16 height   8 u32 picture id
     12  u32 check value of the look's .ALT file, 0 in BEFORE
     16  u32 CRC-32 of everything after the header   20 u32 length of that   24 8 zeros
     32  width*height u16, R<<12 | G<<8 | B<<4 | 15, already dithered
         only in BEFORE: the plain picture once more as U Y0 V Y1. The picture id is the CRC-32 of these bytes. */
final class SampleFile {
 static final int HEAD=32;
 final int id;
 /** Finished pixels, and the picture for the LUT code (null when it has a look). */
 final byte[] pixels,yuv;
 private SampleFile(int id,byte[] p,byte[] y){this.id=id;pixels=p;yuv=y;}
 private static void check(boolean ok,String s)throws IOException{if(!ok)throw new IOException(s);}
 static File before(File dir){return new File(dir,"BEFORE.SMP");}
 static File after(File dir,int look){return new File(dir,String.format(Locale.US,"%08X.SMP",look));}
 static SampleFile before(File dir,int w,int h)throws IOException{return read(before(dir),w,h,0,true,0);}
 /** Only when it belongs to this BEFORE and this look. */
 static SampleFile after(File dir,int w,int h,int look,int id)throws IOException{return read(after(dir,look),w,h,look,false,id);}
 private static SampleFile read(File f,int w,int h,int look,boolean plain,int id)throws IOException{
    int one=w*h*2,all=plain?2*one:one;
    check(f.length()==HEAD+all,"Wrong size "+f.length());
    byte[] head=new byte[HEAD],p=new byte[one],y=plain?new byte[one]:null;
    DataInputStream in=new DataInputStream(new FileInputStream(f));
    try{in.readFully(head);in.readFully(p);if(plain)in.readFully(y);}catch(EOFException e){throw new IOException("Incomplete file");}finally{in.close();}
    ByteBuffer b=ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
    check(b.getInt(0)==0x31504d53,"Not an SMP1 file");
    check((b.getShort(4)&0xffff)==w&&(b.getShort(6)&0xffff)==h&&b.getInt(20)==all,"Another picture size");
    check(b.getInt(12)==look,"For another look");
    check(b.getLong(24)==0,"Newer file");
    CRC32 c=new CRC32();c.update(p);if(plain)c.update(y);
    check((int)c.getValue()==b.getInt(16),"Damaged file");
    if(plain){c.reset();c.update(y);id=(int)c.getValue();}
    check(b.getInt(8)==id,"For another picture");
    return new SampleFile(id,p,y);
 }
}
