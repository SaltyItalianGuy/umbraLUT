// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;

/** Benchmarks of the fast loops (native/bench.c), without a photo and without the shutter. N1 to N9 and D1 to D5 are the names of the tests.
    Every time is in nanoseconds. A result below 0 is one of the errors here, and then nothing was timed.
    Addresses are plain numbers, each with the size of the memory behind it. The library checks every range against that size, but it has
    to trust the address and the size themselves. Rows of a photo are U Y V Y, 4 bytes for 2 pixels.
    Longest call: under 2 s on an a7. ESTIMATED from 0.8 to 1.4 s for a whole photo on 2 or 3 cores, never measured.
    Run all checks on one thread first. After that look(), raw(), read() and write() may run on several. */
final class Bench {
 static {System.loadLibrary("umbraprobe");}
 private Bench(){}
 /** Address 0 or not on a multiple of 4 (rows and copies: 8). A range that leaves the memory. A choice or number that isn't allowed. */
 static final int ADDRESS=-1,SIZE=-2,CHOICE=-3;
 /** Its check has not run since the app started, or it failed. The check found a wrong byte. No ARMv7 with VFP. Two ranges overlap. */
 static final int UNCHECKED=-4,DIFFERENT=-5,PROCESSOR=-6,OVERLAP=-7;
 private static final String[] ERRORS={"address","size","choice","unchecked","different","processor","overlap"};
 static String error(long r){return r>=0?"":r<-ERRORS.length?"unknown":ERRORS[(int)-r-1];}

 // ---- N1, processor and memory ----
 /** ARMv7 with VFP, as the fast loops need it. Without it they refuse with PROCESSOR. */
 static native boolean able();
 /** What the system says about processor, clock and memory. Without the serial number. */
 static String facts(){
    StringBuilder o=new StringBuilder();lines("/proc/cpuinfo",60,o);lines("/proc/meminfo",6,o);
    for(int c=0;c<4;c++)for(String f:new String[]{"scaling_cur_freq","cpuinfo_max_freq"}){
       String p="/sys/devices/system/cpu/cpu"+c+"/cpufreq/"+f;if(new File(p).exists()){o.append("cpu").append(c).append(' ').append(f).append(' ');lines(p,1,o);}
    }
    return o.toString();
 }
 private static void lines(String path,int most,StringBuilder o){
    try{
       BufferedReader r=new BufferedReader(new FileReader(path),1024);
       try{String s;while(most-->0&&(s=r.readLine())!=null)if(!s.startsWith("Serial"))o.append(s).append('\n');}finally{r.close();}
    }catch(IOException e){o.append(path).append(" can't be read\n");}
 }
 /** The core this thread is on, or -1. */
 static native int cpu();
 /** Asks for cores for this thread only, one bit each. Never core 0, it is Sony's. Returns the cores it then has. 0 only asks. */
 static native int cores(int mask);

 // ---- Memory of our own ----
 /** At most 8 MB, not touched yet. 0 when there is none. Look at the free memory first, then touch() it 1 MB at a time and look again. */
 static native long room(int bytes);
 /** Makes bytes from at on real. At most 1 MB in one call. */
 static native int touch(long p,int size,int at,int bytes);
 /** Gives back what room() gave, with exactly that address. */
 static native void drop(long p);
 /** The next multiple of 4096. Ask room() for 4096 bytes more, use this address, and drop() the first one. */
 static long page(long p){return (p+4095)&~4095L;}
 /** A number for the content, to log with each time. At most 4 MB. */
 static native long sum(long p,int size,int at,int bytes);

 // ---- N2, size and speed of the caches ----
 /** Time for steps reads, each of which has to wait for the one before. They go in random order through all places that are step bytes apart
     in the first span bytes, and overwrite them. Step 32: caches. Step 4096+32: also the page lists, from a span of about 64 KB on, because fewer places
     say nothing. span at least two steps and at most 4 MB, steps at most 2000000. */
 static native long chase(long p,int size,int span,int step,int steps);

 // ---- N3, what a call costs ----
 /** Does nothing. Time many in Java, like cpu(). The third cost is look() with one row. */
 static native void empty();
 /** Time for n looks at the clock, at most 200000. The app's loop does 4 for each row. */
 static native long clocks(int n);

 // ---- N4 to N7 and D5, the look on a developed photo ----
 /** Bytes of a table with its lists, and the widest row. For N6 put the same table once on a page() and once 8 bytes behind one. */
 static final int TABLE=(524288+768)*4,WIDEST=12288;
 /** A made-up look with Studio's steps. style: 0 smooth, 1 any bytes, 2 the largest and smallest changes. seed: never 0. */
 static native int table(long p,int size,int style,int seed);
 /** The same look in page tiles, into another place of TABLE bytes. Only for ways with TILED. */
 static native int tile(long from,int fromSize,long to,int toSize);
 /** Made-up rows without gaps. style: 0 smooth, 1 like a photo with little noise, 2 much noise, 3 any bytes. At most 256 rows. */
 static native int strip(long p,int size,int width,int rows,int style,int seed);
 /** How to do it. 0 is the app's loop. The others add up: AHEAD_2, _4 or _6 (one of them) ask for the table entries of so many pairs before
     using them, SHORT is shorter arithmetic, TILED needs a table from tile(), READY takes the pattern from a list made once. */
 static final int TODAY=0,AHEAD_2=1,AHEAD_4=2,AHEAD_6=3,SHORT=4,TILED=8,READY=16,WAYS=32;
 /** Bytes of work memory for check(). */
 static int checkBytes(int width){return 24*(width+24);}
 /** Compares a way with the plain code on all 64 rows of the pattern with random and extreme bytes, into another place and in place, and looks
     for bytes written between the rows. 0: every byte the same. look() refuses a way and chunk before this, and rows wider than the ones checked. Run it
     with tables of style 1 and 2. A way that failed once stays refused until the app ends. tiled: made by tile() from table, only for TILED, else 0. */
 static native int check(long table,int tableSize,long tiled,int tiledSize,long work,int workSize,int width,int how,int chunk,int seed);
 /** The look on rows (at most 256), from byte at of one memory to byte out of another, or in place. A call is one job: for N7 call it with
     8, 16 or 32 rows from several threads. table: the tiled one for TILED, a wrong one gives wrong colours.
     chunk 0: the app's loop exactly, with its clock calls (only TODAY, after a check with chunk WIDEST). Otherwise columns of chunk bytes, a
     multiple of 8 from 64 on. From the width on it is whole rows. TODAY needs a multiple of 256 or whole rows.
     In place the photo changes every time, so fill it again before each run that is to be compared. */
 static native long look(long from,int fromSize,int at,int stride,long to,int toSize,int out,int outStride,int width,int rows,long table,int tableSize,int row,int how,int chunk);

 // ---- N9, the look inside a RAW ----
 /** Bytes of a table, of a sensor row, and of a row for a DNG. */
 static final int RAW_TABLE=524288*4+3*2048*2,RAW_LINE=6048,DNG_LINE=8316;
 /** style: 0 smooth, 1 any bytes. */
 static native int rawTable(long p,int size,int style,int seed);
 /** Rows of sensor data, an even number up to 256. style: 0 smooth, 1 noisy, 2 any bytes. */
 static native int rawStrip(long p,int size,int rows,int style,int seed);
 /** Bytes of work memory for rawCheck(). */
 static final int RAW_CHECK=16*(RAW_LINE+DNG_LINE);
 /** As check(), for both forms and all 64 rows of the pattern. how: 0 the app's loop, 1 asks for 8 table entries before using them. */
 static native int rawCheck(long table,int tableSize,long work,int workSize,int how,int seed);
 /** out 0: ARW, in place. Otherwise the DNG form goes there and the data stays. row and rows: even, at most 256 rows. */
 static native long raw(long p,int size,long table,int tableSize,long out,int outSize,int row,int rows,int how);

 // ---- D1 to D5, the memory of the image chip. a7 only, as the last tests ----
 // One buffer of 3 MB, asked for once. If the camera refuses it, stop. Save nothing while it exists. Unmap and release it in a finally.
 // D5 is look() in place on that buffer, with rows 12128 bytes apart.
 /** The address for the calls here, from what the app's Direct.map or Direct.pretend returned, and the same bytes as there. Valid until
     Direct.unmap. Any other number crashes. */
 static native long data(long direct,int bytes);
 /** D1. Reads the same bytes ns.length times (2 to 16), one word of every 32 bytes, and gives the time of each. When the second is
     not much faster than the first, the memory is not cached. Compare with normal memory. At most 1 MB. */
 static native int passes(long p,int size,int at,int bytes,long[] ns);
 /** Ways to copy: the system's memcpy, LDM of 32 bytes, VLDM of 32, of 64 and of two times 64 bytes. The app reads with the last and writes with VLDM_64. */
 static final int MEMCPY=0,LDM_32=1,VLDM_32=2,VLDM_64=3,VLDM_128=4,COPIES=5;
 /** Bytes of normal memory at the other end of a copy, and of work memory for copyCheck(). */
 static final int PIECE=12288,COPY_CHECK=2*(2*PIECE+256);
 /** Every way has to pass this first, on normal memory. */
 static native int copyCheck(long work,int workSize,int way,int seed);
 /** D2 and D4. Reads bytes (a multiple of 128, at most 4 MB) from byte at on, a multiple of 8. They go to work in pieces of 12288, always
     to the same place, so that normal memory costs little. For D4 each thread has its own work. */
 static native long read(long p,int size,int at,int bytes,long work,int workSize,int way);
 /** D3. The other way round: the first 12288 bytes of work, again and again. */
 static native long write(long p,int size,int at,int bytes,long work,int workSize,int way);
}
