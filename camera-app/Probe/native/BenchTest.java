// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** Runs the benchmark library on the PC, where C stands in for the ARM instructions: every way must give the bytes of the app's loop, and
    every wrong range must be refused. Says nothing about speed, and the ARM instructions themselves are only checked on the camera. */
public final class BenchTest {
 private static int done;
 private static void is(long got,long want,String what){done++;if(got!=want)throw new AssertionError(what+": "+got+" "+Bench.error(got)+", not "+want);}
 private static void timed(long ns,String what){done++;if(ns<0)throw new AssertionError(what+": "+Bench.error(ns));}
 private static long take(int bytes){
    long p=Bench.room(bytes+4096);if(p==0)throw new AssertionError("no memory");
    long q=Bench.page(p);for(int at=0;at<bytes;at+=1<<20)is(Bench.touch(q,bytes,at,Math.min(1<<20,bytes-at)),0,"touch");return q;
 }
 public static void main(String[] a){
    final int T=Bench.TABLE,W=12000,G=12128,N=64*G,wide=Bench.WIDEST;
    long map=take(T+8),tiles=take(T),x=take(N),y=take(N),work=take(2*Bench.RAW_CHECK);
    is(Bench.able()?1:0,1,"able");timed(Bench.clocks(1000),"clocks");Bench.empty();
    // Nothing runs unchecked
    is(Bench.look(x,N,0,G,y,N,0,G,W,8,map,T,0,Bench.TODAY,0),Bench.UNCHECKED,"look before check");
    is(Bench.raw(x,N,map,T,0,0,0,2,0),Bench.SIZE,"raw table too small");
    is(Bench.read(x,N,0,128,work,Bench.PIECE,0),Bench.UNCHECKED,"read before check");
    is(Bench.table(map,T,1,5),0,"table");is(Bench.check(map,T,0,T,work,Bench.checkBytes(8),8,3,wide,1),0,"narrow check");
    is(Bench.look(x,N,0,G,y,N,0,G,W,8,map,T,0,3,wide),Bench.UNCHECKED,"wide look after a narrow check");
    is(Bench.check(map,T,0,T,map+4096,Bench.checkBytes(W),W,0,wide,1),Bench.OVERLAP,"work memory over the table");
    // Every way, all pattern rows, looks of three styles, columns of several widths, and rows that don't end on 8 pairs
    int[] chunks={64,72,512,1024,1536,3072,6000,W,wide};
    for(int style=2;style>=0;style--){
       is(Bench.table(map,T,style,style+7),0,"table");is(Bench.tile(map,T,tiles,T),0,"tile");
       for(int how=0;how<Bench.WAYS;how++)for(int chunk:chunks)for(int width:new int[]{W,264,8}){
          boolean allowed=how!=0||chunk%256==0||chunk>=width;
          is(Bench.check(map,T,(how&Bench.TILED)!=0?tiles:0,T,work,Bench.checkBytes(width),width,how,chunk,style+3),allowed?0:Bench.CHOICE,"check way "+how+" chunk "+chunk+" width "+width+" style "+style);
       }
    }
    // A table 8 bytes off, and a photo with gaps between the rows. All ways give one result
    is(Bench.table(map+8,T,1,5),0,"table");is(Bench.tile(map+8,T,tiles,T),0,"tile");
    for(int style=0;style<4;style++){
       long first=-1;
       for(int how=0;how<Bench.WAYS;how++)for(int chunk:new int[]{0,1536,wide}){
          if(chunk==0&&how!=0)continue;
          is(Bench.strip(x,N,G,64,style,9),0,"strip");is(Bench.strip(y,N,G,64,3,4),0,"strip");
          long m=(how&Bench.TILED)!=0?tiles:map+8;
          timed(Bench.look(x,N,0,G,y,N,0,G,W,64,m,T,5,how,chunk),"look");long s=Bench.sum(y,N,0,N);if(first<0)first=s;is(s,first,"look "+how+" chunk "+chunk);
       }
    }
    // Refused, and nothing behind the end
    is(Bench.look(x,N,0,G,y,N,0,G,W,65,map+8,T,0,0,0),Bench.SIZE,"a row too many");
    is(Bench.look(x,N,0,G,y,N-G,0,G,W,64,map+8,T,0,0,0),Bench.SIZE,"a row too many, to");
    is(Bench.look(x,N,0,G,x,N,8,G,W,8,map+8,T,0,0,0),Bench.OVERLAP,"over itself");
    is(Bench.look(x,N,0,G,map+8,T,0,G,W,8,map+8,T,0,0,0),Bench.OVERLAP,"over the table");
    is(Bench.look(x,N,4,G,y,N,0,G,W,8,map+8,T,0,0,0),Bench.CHOICE,"byte 4");
    is(Bench.look(x,N,-8,G,y,N,0,G,W,8,map+8,T,0,0,0),Bench.CHOICE,"before the start");
    is(Bench.look(x,N,0,G,y,N,0,G,W,257,map+8,T,0,0,0),Bench.CHOICE,"too long");
    is(Bench.look(0,N,0,G,y,N,0,G,W,8,map+8,T,0,0,0),Bench.ADDRESS,"address 0");
    is(Bench.look(x,N,0,G,y,N,0,G,W,8,map+8,T-4,0,0,0),Bench.SIZE,"short table");
    is(Bench.look(x,N,0,G,y,N,0,G,W,8,map+8,T,0,32,wide),Bench.CHOICE,"way 32");
    is(Bench.look(x,N,0,G,y,N,0,G,W,8,map+8,T,0,1,0),Bench.CHOICE,"clocks in another way");
    is(Bench.look(x,N,0,G,y,N,0,G,W,8,map+8,T,0,1,256),Bench.UNCHECKED,"chunk without a check");
    is(Bench.check(map+8,T,0,T,work,Bench.checkBytes(W)-1,W,0,wide,1),Bench.SIZE,"short work memory");
    is(Bench.check(map+8,T,0,T,work,Bench.checkBytes(W),W,Bench.TILED,wide,1),Bench.ADDRESS,"no tiles");
    is(Bench.tile(map+8,T,map+8,T),Bench.OVERLAP,"tiles over the table");
    is(Bench.strip(x,N,G,65,0,1),Bench.SIZE,"long strip");is(Bench.touch(x,N,N,1),Bench.SIZE,"touch behind");is(Bench.sum(x,N,4,N),Bench.SIZE,"sum behind");
    // The look inside a RAW
    long raw=take(Bench.RAW_TABLE);int R=64*Bench.RAW_LINE,D=64*Bench.DNG_LINE;
    for(int style=0;style<2;style++){
       is(Bench.rawTable(raw,Bench.RAW_TABLE,style,3),0,"RAW table");
       for(int how=0;how<2;how++)for(int seed=1;seed<6;seed++)is(Bench.rawCheck(raw,Bench.RAW_TABLE,work,Bench.RAW_CHECK,how,seed),0,"RAW check "+how);
       for(int noise=0;noise<3;noise++)for(int form=0;form<2;form++){
          long first=-1;
          for(int how=0;how<2;how++){
             is(Bench.rawStrip(x,N,64,noise,8),0,"RAW strip");
             timed(Bench.raw(x,R,raw,Bench.RAW_TABLE,form==0?0:y,D,2,64,how),"RAW");long s=form==0?Bench.sum(x,N,0,R):Bench.sum(y,N,0,D);if(how==0)first=s;is(s,first,"RAW look");
          }
       }
    }
    is(Bench.raw(x,R-4,raw,Bench.RAW_TABLE,0,0,0,64,0),Bench.SIZE,"RAW too short");is(Bench.raw(x,R,raw,Bench.RAW_TABLE,y,D-4,0,64,0),Bench.SIZE,"DNG too short");
    is(Bench.raw(x,R,raw,Bench.RAW_TABLE,raw,D,0,64,0),Bench.OVERLAP,"DNG over the table");
    is(Bench.raw(x,R,raw,Bench.RAW_TABLE,x+4,D,0,64,0),Bench.OVERLAP,"DNG over the RAW");is(Bench.raw(x,R,raw,Bench.RAW_TABLE,0,0,1,64,0),Bench.CHOICE,"odd row");
    // Copies, the ring of places, reading twice
    for(int way=0;way<Bench.COPIES;way++){
       is(Bench.copyCheck(work,Bench.COPY_CHECK,way,6),0,"copy "+way);
       timed(Bench.read(x,N,8,128*1000,work,Bench.PIECE,way),"read");timed(Bench.write(x,N,32,128*1000,work,Bench.PIECE,way),"write");
       is(Bench.write(x,N,N-128,256,work,Bench.PIECE,way),Bench.SIZE,"write behind");
    }
    is(Bench.read(x,N,0,1280,x+640,Bench.PIECE,0),Bench.OVERLAP,"read over itself");is(Bench.read(x,N,0,100,work,Bench.PIECE,0),Bench.CHOICE,"not 128");
    for(int step:new int[]{32,4096+32})for(int kb=16;kb<=512;kb*=2)timed(Bench.chase(x,N,kb<<10,step,10000),"chase");
    is(Bench.chase(x,N,N+4,32,10),Bench.SIZE,"chase behind");is(Bench.chase(x,N,32,32,10),Bench.CHOICE,"one place");is(Bench.chase(x,N,N,16,10),Bench.CHOICE,"step 16");
    long[] ns=new long[4];is(Bench.passes(x,N,0,16384,ns),0,"passes");is(Bench.passes(x,N,0,16384,new long[17]),Bench.CHOICE,"17 passes");is(Bench.passes(x,N,0,16384,null),Bench.CHOICE,"no list");
    is(Bench.data(0,8),Bench.ADDRESS,"no handle");
    System.out.println("PASS benchmark library on the PC, "+done+" checks");
 }
}
