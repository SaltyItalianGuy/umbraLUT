// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
/** Sony's notes in a JPEG, as far as Header.java reads them. The tag lists are those of raw/FRONT.BIN, the values are made up. */
final class HostJpeg {
 private static final int SIZE=65000,NOTES=11805,VIEW=2000;
 private static void put2(byte[] b,int p,int v){b[p]=(byte)v;b[p+1]=(byte)(v>>8);}
 private static void put4(byte[] b,int p,int v){put2(b,p,v);put2(b,p+2,v>>>16);}
 private static int get2(byte[] b,int p){return b[p]&255|(b[p+1]&255)<<8;}
 private static int tag(byte[] b,int at,int key){for(int i=0,n=get2(b,at);i<n;i++)if(get2(b,at+2+12*i)==key)return at+2+12*i;throw new IllegalStateException("Tag "+key);}
 /** Every save of a session enciphers one block once more. */
 static byte[] notes(byte[] front,int saves){
    byte[] w=new byte[1000];new java.util.Random(3).nextBytes(w);put2(w,0x2b6,2412);put2(w,0x2b8,1024);put2(w,0x2ba,1688);
    for(int k=0;k<saves;k++)for(int i=0;i<w.length;i++){int v=w[i]&255;if(v<249)w[i]=(byte)(v*v%249*v%249);}
    byte[] x=java.util.Arrays.copyOf(front,SIZE);put4(x,830,624);put4(x,842,416);put4(x,2998,416);put4(x,3002,624);System.arraycopy(w,0,x,NOTES,w.length);
    // The preview lies in a segment of its own behind the notes.
    int m=tag(x,1126,0xa100);put2(x,m,0x2001);put4(x,m+4,VIEW+32);put4(x,m+8,SIZE+4);
    byte[] o=new byte[10+SIZE+4+32+VIEW];o[0]=-1;o[1]=-31;o[2]=(byte)(SIZE+8>>8);o[3]=(byte)(SIZE+8);o[4]='E';o[5]='x';o[6]='i';o[7]='f';System.arraycopy(x,0,o,10,SIZE);
    int s=10+SIZE;o[s]=-1;o[s+1]=-30;o[s+2]=(byte)(VIEW+34>>8);o[s+3]=(byte)(VIEW+34);o[s+36]=0;o[s+37]=-40;return o;
 }
}
