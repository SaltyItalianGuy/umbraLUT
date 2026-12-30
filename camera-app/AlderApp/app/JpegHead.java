// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

import java.io.*;
import java.nio.*;

/**
 * What the photo viewer needs from a JPEG without decoding the photo: where the two small pictures inside it are, how the
 * camera was held and the exposure. Sony puts a 160 x 120 picture near the front and a 1616 x 1080 one behind the photo.
 * Both are made from the finished photo, so they show the look (checked on photos from 0.55).
 */
final class JpegHead {
 /** The a7 needs about 42 KB up to the photo itself. */
 static final int FRONT=65536;
 int turn=1,shutterN,shutterD,aperture,iso;
 int thumbAt,thumbSize;long viewAt;int viewSize;
 int width,height;
 /** Null when this is not a complete JPEG yet, for example while Sony is still writing it. */
 static JpegHead read(RandomAccessFile f,byte[] b)throws IOException{
    long all=f.length();int n=0;
    f.seek(0);
    while(n<b.length&&n<all){int k=f.read(b,n,(int)Math.min(b.length-n,all-n));if(k<=0)break;n+=k;}
    JpegHead h=new JpegHead();
    try{h.parse(b,n);}catch(RuntimeException e){return null;}
    if(h.width==0)return null;
    if(h.viewSize>0){
       // The last thing Sony writes is the end of this picture.
       if(h.viewAt+h.viewSize>all)return null;
       byte[] mark=new byte[2];
       f.seek(h.viewAt);f.readFully(mark);if(mark[0]!=-1||mark[1]!=-40)return null;
    }
    return h;
 }
 private void parse(byte[] b,int n){
    if(n<4||b[0]!=-1||b[1]!=-40)return;
    ByteBuffer all=ByteBuffer.wrap(b,0,n);
    for(int i=2;i+4<n&&b[i]==-1;){
       int kind=b[i+1]&255;
       if(kind==0xda)return;
       int size=all.getShort(i+2)&65535,at=i+4;
       if(kind==0xe1&&at+14<n&&all.getInt(at)==0x45786966&&thumbSize==0)exif(b,at+6,Math.min(n,i+2+size));
       else if(kind==0xe2&&at+12<n&&all.getInt(at)==0x4d504600)second(b,at+4,Math.min(n,i+2+size));
       else if(kind>=0xc0&&kind<=0xc2){height=all.getShort(at+1)&65535;width=all.getShort(at+3)&65535;}
       i+=2+size;
    }
 }
 /** Offsets in both blocks count from their own start. */
 private static ByteBuffer block(byte[] b,int from,int to){
    ByteBuffer t=ByteBuffer.wrap(b,from,to-from).slice();
    return t.order(t.get(0)=='I'?ByteOrder.LITTLE_ENDIAN:ByteOrder.BIG_ENDIAN);
 }
 private void exif(byte[] b,int from,int to){
    ByteBuffer t=block(b,from,to);
    int d=t.getInt(4),n=t.getShort(d)&65535,more=0;
    for(int k=0;k<n;k++){int e=d+2+12*k,tag=t.getShort(e)&65535;if(tag==0x112)turn=t.getShort(e+8);else if(tag==0x8769)more=t.getInt(e+8);}
    int next=t.getInt(d+2+12*n);
    if(more>0){
       n=t.getShort(more)&65535;
       for(int k=0;k<n;k++){
          int e=more+2+12*k,tag=t.getShort(e)&65535;
          if(tag==0x829a){int p=t.getInt(e+8);shutterN=t.getInt(p);shutterD=t.getInt(p+4);}
          else if(tag==0x829d){int p=t.getInt(e+8),q=t.getInt(p+4);if(q>0)aperture=(int)(t.getInt(p)*100L/q);}
          else if(tag==0x8827)iso=t.getShort(e+8)&65535;
       }
    }
    if(next>0&&next+2<t.capacity()){
       int at=0,size=0;n=t.getShort(next)&65535;
       for(int k=0;k<n;k++){int e=next+2+12*k,tag=t.getShort(e)&65535;if(tag==0x201)at=t.getInt(e+8);else if(tag==0x202)size=t.getInt(e+8);}
       if(at>0&&size>0&&at+size<=t.capacity()){thumbAt=from+at;thumbSize=size;}
    }
 }
 private void second(byte[] b,int from,int to){
    ByteBuffer t=block(b,from,to);
    int d=t.getInt(4),n=t.getShort(d)&65535;
    for(int k=0;k<n;k++){
       int e=d+2+12*k;
       if((t.getShort(e)&65535)!=0xb002||t.getInt(e+4)<32)continue;
       int list=t.getInt(e+8);long at=t.getInt(list+16+8)&0xffffffffL;int size=t.getInt(list+16+4);
       if(at>0&&size>0&&size<4000000){viewAt=from+at;viewSize=size;}
    }
 }
}
