// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.Locale;

/** B14: the look inside a RAW, with and without asking for the table early. */
final class BenchRaw extends Measure {
 private static final int ROWS=96,IN=ROWS*Bench.RAW_LINE,OUT=ROWS*Bench.DNG_LINE,PAGE=4095;
 private static final String[] STRIPS={"smooth","noisy"},FORMS={"ARW","DNG"};
 BenchRaw(){super("B14","The look inside a RAW",'M',20,"B3");}
 String decides(){return "Whether asking for the table early makes RAW-LUT faster. The card needs most of that time, so little depends on it.";}
 void measure(Kit k)throws Throwable{
    int a=Bench.RAW_TABLE+PAGE&~PAGE,b=a+(IN+PAGE&~PAGE),size=b+Math.max(OUT,Bench.RAW_CHECK);
    long block=memory(k,size+4096),table=Bench.page(block),in=table+a,out=table+b;
    try{
       int ways=0;
       for(int style=1;style>=0;style--){
          good(Bench.rawTable(table,Bench.RAW_TABLE,style,3),"RAW table");ways=0;
          for(int how=0;how<2;how++){int r=Bench.rawCheck(table,Bench.RAW_TABLE,out,Bench.RAW_CHECK,how,2);if(r!=Bench.DIFFERENT||how==0)good(r,"RAW loop");if(r==0)ways++;}
       }
       k.need(ways==2,"The way that asks early gives other bytes");
       for(int s=0;s<STRIPS.length;s++)for(int form=0;form<2;form++){
          Times t=new Times(2);long[] sum=new long[2];
          for(int round=0;round<Times.ROUNDS;round++)for(int i=0;i<2;i++){
             int j=Times.order(round,i,2);pace(k);
             // An ARW changes in its place, so it is made anew each time.
             good(Bench.rawStrip(in,IN,ROWS,s,5),"RAW strip");
             t.add(j,good(Bench.raw(in,IN,table,Bench.RAW_TABLE,form==0?0:out,OUT,0,ROWS,j),"RAW look"));
             if(round==0)sum[j]=good(form==0?Bench.sum(in,IN,0,IN):Bench.sum(out,OUT,0,OUT),"Sum");
          }
          k.need(sum[0]==sum[1],"The two loops give different bytes");
          String of=String.format(Locale.US,"%.1f%%",100.0*t.median(1)/t.median(0));
          k.put(FORMS[form]+", "+STRIPS[s],"now "+t.text(0)+" / early "+t.text(1)+", "+of);k.note(FORMS[form]+", "+STRIPS[s]+": "+of+" of today's time");
       }
    }finally{PackedLut.drop(block);}
 }
}
