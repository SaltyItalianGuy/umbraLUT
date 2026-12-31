// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.DataInputStream;
import java.nio.ByteBuffer;
import java.util.*;

/** The memory and the runs of the tests that time the look: 256 made-up rows that lie as in a photo, and made-up tables. The look works in
    place, on a fresh copy each time. */
final class Loops {
 static final int ROWS=256,WIDE=12000,LINE=12128,SIZE=ROWS*LINE;
 /** How the steps lie in the looks that Umbra Lab makes today, see newsteps.h. */
 static final int KIND=15;
 static final String[] STRIPS={"smooth","photo","noisy"};
 /** Room for one table, also 8 bytes behind the start of a page. */
 private static final int EACH=(Bench.TABLE+8+4095)&~4095;
 private final Kit k;private final int tables;private long block,from;private final ByteBuffer into;
 /** The strip as it was made, and the place where the look works on it. */
 final long pure,work;
 /** tables: 1, or 2 when the second gets the first one in page tiles. A third is the first one again, 8 bytes behind the start of a page. */
 Loops(Kit k,int tables)throws Exception{
    this.k=k;this.tables=tables;
    block=Measure.memory(k,2*SIZE+tables*EACH+4096);
    pure=Bench.page(block);work=pure+SIZE;into=PackedLut.wrap(work,SIZE);
    try{from=Direct.pretend(pure,SIZE);}catch(Exception e){close();throw e;}
 }
 void close(){if(from!=0)Direct.unmap(from);if(block!=0)PackedLut.drop(block);from=block=0;}
 long table(int i){return work+SIZE+i*(long)EACH+(i==2?8:0);}
 long table(Way w){return table(w.tiled()?1:0);}
 /** All tables. style: 0 smooth, 1 any bytes, 2 the largest and smallest changes. */
 void look(int style)throws Exception{
    Measure.good(Bench.table(table(0),Bench.TABLE,style,7+style),"Table");
    if(tables>1)Measure.good(Bench.tile(table(0),Bench.TABLE,table(1),Bench.TABLE),"Tiles");
    if(tables>2)Measure.good(Bench.table(table(2),Bench.TABLE,style,7+style),"Table");
 }
 /** Whether a way gives the bytes of the plain code on all 64 rows of the pattern. Uses the working place. */
 boolean same(Way w,int width,int seed)throws Fail{
    int r=Bench.check(table(0),Bench.TABLE,w.tiled()?table(1):0,Bench.TABLE,work,SIZE,width,w.how,w.chunk==0?Way.WHOLE:w.chunk,seed);
    if(r==Bench.DIFFERENT)return false;
    Measure.good(r,"Check of "+w.name());return true;
 }
 /** The library times nothing that was not checked in this process. Leaves out what B3 or this check found wrong, and then makes the smooth look. */
 List<Way> right(Measure m,List<Way> all)throws Exception{
    int out=Way.out(k.journal.read());ArrayList<Way> l=new ArrayList<Way>(all);
    for(int style=2;style>0;style--){
       look(style);
       for(Iterator<Way> i=l.iterator();i.hasNext();){
          Way w=i.next();m.pace(k);
          if((out>>>w.how&1)==0&&same(w,WIDE,style))continue;
          k.need(w!=Way.TODAY,"Today's loop gives other bytes than the plain code");i.remove();k.put("left out",w.name());
       }
    }
    look(0);return l;
 }
 void strip(int i)throws Exception{
    if(i==1)photo();else Measure.good(Bench.strip(pure,SIZE,LINE,ROWS,i,3+i),"Strip");
    k.beat();
 }
 /** Some rows of the sample picture, 14 times as large and with a little noise. */
 private void photo()throws Exception{
    byte[] a=new byte[428*239*2],row=new byte[LINE];
    DataInputStream in=new DataInputStream(k.screen.getAssets().open("SAMPLE.YUV"));try{in.readFully(a);}finally{in.close();}
    ByteBuffer o=PackedLut.wrap(pure,SIZE);int x=1;
    for(int y=0;y<ROWS;y++){
       int at=(110+y/14)*856;
       for(int i=0;i<LINE;i+=4){
          int s=at+Math.min(213,i/56)*4;x^=x<<13;x^=x>>>17;x^=x<<5;
          for(int b=0;b<4;b++){int v=(a[s+b]&255)+(x>>8*b&3)-1;row[i+b]=(byte)(v<0?0:v>255?255:v);}
       }
       o.put(row);
    }
 }
 /** The strip as it was made, in the working place. */
 void refill()throws Fail{k.need(Direct.take(from,0,LINE,LINE,ROWS,into,0),"The strip was not copied");}
 /** One pass over the strip, in ns. */
 long time(Way w,long table)throws Fail{
    refill();
    return Measure.good(Bench.look(work,SIZE,0,LINE,work,SIZE,0,LINE,WIDE,ROWS,table,Bench.TABLE,0,w.how,w.chunk),w.name());
 }
 /** Times the ways on the three strips. The first has to be today's loop with its own table. Returns the others with their scores, best
     first. One that gives other bytes than today's loop here is not among them, and one with a note is only there to be seen. */
 List<Way> race(Measure m,List<Way> l,long[] table,String[] notes)throws Exception{
    int n=l.size();int[] score=new int[n];StringBuilder[] text=new StringBuilder[n];for(int i=0;i<n;i++)text[i]=new StringBuilder();
    for(int s=0;s<STRIPS.length;s++){
       k.note("Strip "+(s+1)+" of 3, "+STRIPS[s]+", "+n+" ways");strip(s);
       Times t=new Times(n);long[] sum=new long[n];
       for(int round=0;round<Times.ROUNDS;round++)for(int i=0;i<n;i++){
          int j=Times.order(round,i,n);m.pace(k);t.add(j,time(l.get(j),table[j]));
          if(round==0)sum[j]=Measure.good(Bench.sum(work,SIZE,0,SIZE),"Sum");
       }
       for(int i=0;i<n;i++){
          int of=(int)(1000*t.median(i)/t.median(0));if(sum[i]!=sum[0])score[i]=Integer.MAX_VALUE;
          score[i]=Math.max(score[i],of);
          text[i].append(s==0?"":" / ").append(STRIPS[s]).append(' ').append(t.text(i)).append(", ").append(of).append(sum[i]==sum[0]?"":" OTHER BYTES");
       }
    }
    ArrayList<Way> r=new ArrayList<Way>();
    for(int i=0;i<n;i++){
       k.put(l.get(i).name()+(notes[i]==null?"":" "+notes[i]),text[i]);
       if(l.get(i)!=Way.TODAY&&notes[i]==null&&score[i]!=Integer.MAX_VALUE)r.add(l.get(i).scored(score[i]));
    }
    Collections.sort(r,new Comparator<Way>(){public int compare(Way a,Way b){return a.score-b.score;}});
    return r;
 }
 /** Keeps the two best in the journal and tells the owner. */
 void keep(List<Way> l)throws Exception{
    k.need(!l.isEmpty(),"No other way gives the right bytes");
    k.step(Way.record(l));Way w=l.get(0);
    k.note("Best: "+w.name()+", "+String.format(Locale.US,"%.1f",w.score/10.0)+"% of today's time on its worst strip");
 }
}
