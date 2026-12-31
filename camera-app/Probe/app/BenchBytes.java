// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.nio.ByteBuffer;

/** B3: no loop is timed, or gets near a photo, that does not give the bytes of the plain code. */
final class BenchBytes extends Measure {
 BenchBytes(){super("B3","Right bytes from every loop",'M',40);}
 String decides(){return "Which loops may be tried. One wrong byte and a loop is out, however fast it is.";}
 String freeze(){return "The app ends by itself if the processor does not know an instruction. The camera should go on.";}
 void measure(Kit k)throws Throwable{
    // An unknown instruction cannot be caught, so this comes first.
    k.need(Bench.able(),"This processor cannot run the fast loops");
    Loops m=new Loops(k,2);int out=0;
    try{
       for(int style=2;style>0;style--){
          m.look(style);k.step("the app's own code, table "+style);
          k.need(Direct.fast(m.table(0),Loops.KIND)&&app(m,style),"The app's fast loop gives other bytes than its plain one");
          for(int how=0;how<Bench.WAYS;how++){
             k.step("way "+how+", table "+style);
             boolean ok=true;
             // Whole rows and columns on a photo's row, then every kind of border on a row that does not end on 8 pairs.
             for(int chunk:new int[]{Way.WHOLE,1536}){pace(k);if(chunk==Way.WHOLE||style==1)ok&=m.same(new Way(how,chunk),Loops.WIDE,style+3);}
             for(int chunk:new int[]{Way.WHOLE,256,72,64})if(Way.allowed(how,chunk))ok&=m.same(new Way(how,chunk),264,style+5);
             if(!ok&&(out>>>how&1)==0){out|=1<<how;k.note("Out: "+new Way(how,0).name());}
          }
          k.note("Table "+(3-style)+" of 2 done");
       }
       k.put("ways out",Integer.toHexString(out));k.need((out&1)==0,"Today's loop gives other bytes than the plain code");
       k.step("RAW and copies");raw(k,m);copies(k,m);
       k.step(Way.wrong(out));k.note("Right: "+(Bench.WAYS-Integer.bitCount(out))+" of "+Bench.WAYS+" ways");
    }finally{m.close();}
 }
 /** libstrip.so, on 64 rows of any bytes. */
 private static boolean app(Loops m,int seed)throws Exception{
    int n=64*Loops.LINE;
    for(long p:new long[]{m.pure,m.work})good(Bench.strip(p,Loops.SIZE,Loops.LINE,64,3,seed),"Strip");
    long q=Direct.pretend(m.work,n);
    try{
       if(!Direct.tint(m.table(0),PackedLut.wrap(m.pure,n),n,Loops.LINE,0,Loops.KIND,false)||
          !Direct.rows(q,0,Loops.LINE,q,0,Loops.LINE,Loops.LINE,64,m.table(0),0,Loops.KIND,7,2,true,new long[3]))throw new Fail("The app's loop was refused");
    }finally{Direct.unmap(q);}
    return good(Bench.sum(m.pure,Loops.SIZE,0,n),"Sum")==good(Bench.sum(m.work,Loops.SIZE,0,n),"Sum");
 }
 /** The look inside a RAW: both loops of the library, also on blocks with the same place for the largest and the smallest value, and then
     the app's own two on 48 rows without such blocks, which 0.19.1 cannot read. */
 private void raw(Kit k,Loops m)throws Exception{
    long table=m.table(0);boolean ahead=true;                         // the room of two tables holds it
    for(int style=1;style>=0;style--){
       good(Bench.rawTable(table,Bench.RAW_TABLE,style,3),"RAW table");
       for(int how=0;how<2;how++)for(int seed=1;seed<4;seed++){
          pace(k);int r=Bench.rawCheck(table,Bench.RAW_TABLE,m.work,Loops.SIZE,how,seed);
          if(r==Bench.DIFFERENT&&how==1)ahead=false;else good(r,"RAW loop");
       }
    }
    k.put("RAW with places asked for first",ahead?"right":"WRONG BYTES");
    int n=48*Bench.RAW_LINE,far=1<<20,big=48*Bench.DNG_LINE;
    for(long p:new long[]{m.pure,m.work})good(Bench.rawStrip(p,Loops.SIZE,48,1,9),"RAW strip");
    ByteBuffer a=PackedLut.wrap(m.pure,Loops.SIZE),b=PackedLut.wrap(m.work,Loops.SIZE);
    k.need(RawLook.pack(table,a,0,0,48,a,far,false)&&RawLook.pack(table,b,0,0,48,b,far,true)&&RawLook.run(table,a,0,0,48,false)&&RawLook.run(table,b,0,0,48,true),"The app's RAW loop was refused");
    k.need(Bench.sum(m.pure,Loops.SIZE,0,n)==Bench.sum(m.work,Loops.SIZE,0,n),"The app's fast ARW loop gives other bytes than its plain one");
    k.need(Bench.sum(m.pure,Loops.SIZE,far,big)==Bench.sum(m.work,Loops.SIZE,far,big),"The app's fast DNG loop gives other bytes than its plain one");
 }
 /** The ways to copy that the D tests time later on the memory of the image chip. */
 private static void copies(Kit k,Loops m)throws Exception{
    StringBuilder s=new StringBuilder();
    for(int way=0;way<Bench.COPIES;way++){int r=Bench.copyCheck(m.work,Loops.SIZE,way,6);if(r==Bench.DIFFERENT)s.append(' ').append(way);else good(r,"Copy "+way);}
    k.put("ways to copy that are wrong",s.length()==0?"none":s);
 }
}
