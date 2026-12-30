// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import java.io.*;

/** Verify JPEG frame dimensions, an image scan and terminal marker without decoding or storing pixels. */
final class JpegCheck {
 int width,height;
 static final int LIMIT=64*1024*1024;
 int length;
 int next(InputStream s)throws IOException{
    int v=s.read();
    if(v<0||++length>LIMIT)throw new IOException("Incomplete JPEG header");
    return v;
 }
 int word(InputStream s)throws IOException{return next(s)*256+next(s);}
 void check(InputStream source,int w,int h)throws IOException{
    check(source,w,h,0);
 }
 void check(InputStream source,int w,int h,long size)throws IOException{
    if(size>LIMIT)throw new IOException("JPEG limit");
    if(source==null)throw new IOException("No JPEG stream");
    BufferedInputStream s=new BufferedInputStream(source,16384);
    if(word(s)!=0xffd8)throw new IOException("No SOI");
    while(true){
       if(next(s)!=255)throw new IOException("Bad marker");
       int m;do{m=next(s);}while(m==255);
       int n=word(s)-2;if(n<0)throw new IOException("Bad segment");
       if(m==0xc0||m==0xc1||m==0xc2){
          if(n<6)throw new IOException("Short SOF");
          next(s);height=word(s);width=word(s);n-=5;
       }
       while(n>0){long skipped=s.skip(n);if(skipped==0){next(s);n--;}else{n-=skipped;length+=skipped;}}
       if(m==0xda)break;
    }
    if(width!=w||height!=h||w<=0||h<=0)throw new IOException("Unexpected JPEG "+width+"x"+height);
    // With a known file length, seek past compressed pixels. Keep the
    // last 128 KiB for the EOI marker and Sony padding.
    while(size>length+131072L){
       long skip=s.skip(size-length-131072L);
       if(skip<=0)break;
       length+=(int)skip;
    }
    byte[] data=new byte[32768];int previous=-1,end=-1,got,start=length,last=-1,tail=-1;
    while((got=s.read(data))>0){
       if((length+=got)>LIMIT)throw new IOException("JPEG limit");
       // Sony files can be padded to a storage boundary. Track the last
       // nonzero byte and its immediate predecessor across chunk boundaries.
       int i=got-1;
       while(i>=0&&data[i]==0)i--;
       if(i>=0){
          previous=i>0?data[i-1]&255:last;
          end=data[i]&255;tail=length-got+i+1;
       }
       last=data[got-1]&255;
    }
    if(previous!=255||end!=217||tail-start<3)throw new IOException("Missing end marker");
 }
}
