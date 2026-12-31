// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.nio.ByteBuffer;

/** The camera's normal memory. It has 204 MB, and Sony's software needs most of it. Probe 0.79 froze while it took 50 MB in one go with
    14 MB free. So the app looks first, takes a little at a time, and stops while enough is left for the camera (0.80). */
final class Spare {
 static final int MB=1<<20;
 /** What must stay free or be only a copy of files. 49 MB is the least that was ever left in a test that worked (0.77). */
 static final int LEAVE=50;
 private static final long SLOW=400;
 /** For the simulation: this many MB less than there really are. */
 static volatile int less;
 private Spare(){}
 /** MemFree and Cached in kB. */
 static int[] now()throws IOException{
    int[] r={-1,-1};BufferedReader in=new BufferedReader(new FileReader("/proc/meminfo"),2048);
    try{String s;while((s=in.readLine())!=null&&(r[0]<0||r[1]<0)){if(s.startsWith("MemFree:"))r[0]=number(s);else if(s.startsWith("Cached:"))r[1]=number(s);}}finally{in.close();}
    if(r[0]<0||r[1]<0)throw new IOException("The free memory is not known");return r;
 }
 private static int number(String s){int n=0;for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c>='0'&&c<='9')n=n*10+c-'0';}return n;}
 static String text(){try{int[] n=now();return "free kB="+n[0]+" cached kB="+n[1];}catch(IOException e){return Trace.why(e);}}
 /** How many MB the app may still take. */
 static int room()throws IOException{int[] n=now();return (n[0]+n[1])/1024-LEAVE-less;}
 /** Takes memory a megabyte at a time. 0 when the camera would have too little left. Nothing is kept then. */
 static long take(int bytes,Trace log)throws IOException{
    int need=(bytes+MB-1)/MB,has=room();
    log.mark("SPARE needs MB="+need+" may take MB="+has+" / "+text());
    if(has<need)return 0;
    long p=PackedLut.room(bytes),t=Shooter.now(),worst=0;if(p==0)return 0;
    ByteBuffer b=PackedLut.wrap(p,bytes);boolean ok=false;
    try{for(int at=0;at<bytes;at+=MB){
       long s=Shooter.now();for(int i=at;i<Math.min(bytes,at+MB);i+=4096)b.put(i,(byte)0);
       s=Shooter.now()-s;worst=Math.max(worst,s);log.beat();
       if(s>SLOW||room()<0){log.mark("SPARE given back after MB="+(at/MB+1)+" step ms="+s+" / "+text());return 0;}
       android.os.SystemClock.sleep(4);
    }
    ok=true;log.mark("SPARE taken in ms="+(Shooter.now()-t)+" longest step ms="+worst+" / "+text());return p;
    }finally{if(!ok)PackedLut.drop(p);}
 }
}
