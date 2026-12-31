// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;

/** How often Sony has enciphered the notes in a JPEG. Every save of one session does it once more, see Header.java. Only reads. */
final class Layers {
 /** Maker note 0x9408 has the value 1024 at this byte once every layer is off. */
 private static final int NOTE=0x9408,AT=0x2b8,VALUE=1024,MOST=16;
 private Layers(){}
 /** The number, or -1 when the notes are not as expected. */
 static int of(File jpeg)throws IOException{
    byte[] b=new byte[(int)Math.min(jpeg.length(),131072)];DataInputStream in=new DataInputStream(new FileInputStream(jpeg));try{in.readFully(b);}finally{in.close();}
    try{
       int o=2;while((b[o]&255)==0xff&&(b[o+1]&255)!=0xe1)o+=2+((b[o+2]&255)<<8|b[o+3]&255);
       int t=o+10;if((b[o]&255)!=0xff||b[o+4]!='E'||b[o+5]!='x'||two(b,t)!=0x4949)return -1;
       int exif=find(b,t+four(b,t+4),0x8769),maker=exif<0?-1:find(b,t+four(b,exif+8),0x927c);if(maker<0)return -1;
       int at=t+four(b,maker+8),note=find(b,at+(b[at]=='S'&&b[at+1]=='O'?12:0),NOTE);if(note<0)return -1;
       int p=t+four(b,note+8)+AT,x=b[p]&255,y=b[p+1]&255;
       for(int n=0;n<MOST;n++){if((x|y<<8)==VALUE)return n;x=plain(x);y=plain(y);}
       return -1;
    }catch(IndexOutOfBoundsException e){return -1;}
 }
 /** Where the entry of this tag stands, or -1. */
 private static int find(byte[] b,int at,int tag){for(int i=0,n=two(b,at);i<n&&i<300;i++)if(two(b,at+2+12*i)==tag)return at+2+12*i;return -1;}
 private static int plain(int v){if(v>=249)return v;for(int i=0;i<249;i++)if(i*i*i%249==v)return i;return v;}
 private static int two(byte[] b,int p){return b[p]&255|(b[p+1]&255)<<8;}
 private static int four(byte[] b,int p){return two(b,p)|two(b,p+2)<<16;}
}
