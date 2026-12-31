// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** B2: what the app pays for calling fast code often. */
final class BenchCalls extends Measure {
 private static final int N=100000;
 private static final String[] NAMES={"empty loop","call that does nothing","core number","clock in C","sign of life"};
 BenchCalls(){super("B2","Cost of small calls",'M',20);}
 String decides(){return "Whether the four looks at the clock in each row, and jobs of fewer rows, cost anything that matters.";}
 void measure(Kit k)throws Throwable{
    Times t=new Times(NAMES.length);
    for(int round=0;round<Times.ROUNDS;round++)for(int i=0;i<NAMES.length;i++){
       int j=Times.order(round,i,NAMES.length);pace(k);t.add(j,calls(k,j));
    }
    for(int i=0;i<NAMES.length;i++)k.put(NAMES[i],t.each(i,N));
    k.note("For each: call "+t.each(1,N)+". Core "+t.each(2,N)+". Clock "+t.each(3,N));
    k.need(Bench.able(),"This processor cannot run the fast loops");
    Loops m=new Loops(k,1);
    try{
       m.right(this,java.util.Collections.singletonList(Way.TODAY));m.strip(1);
       // All rows in one call, and one row in each call.
       t=new Times(2);int rows=Loops.ROWS;
       for(int round=0;round<Times.ROUNDS;round++)for(int i=0;i<2;i++){int j=Times.order(round,i,2);pace(k);t.add(j,j==0?m.time(Way.TODAY,m.table(0)):single(m));}
       k.put("256 rows in one call",t.text(0));k.put("256 rows in 256 calls",t.text(1));
       long more=(t.median(1)-t.median(0))/(rows-1);k.put("one more call",more+" ns");k.note("A look in one more job costs "+more+" ns");
    }finally{m.close();}
 }
 private static long calls(Kit k,int what)throws Fail{
    if(what==3)return good(Bench.clocks(N),"Clock");
    long t=System.nanoTime();
    switch(what){
       case 0:for(int i=0;i<N;i++);break;
       case 1:for(int i=0;i<N;i++)Bench.empty();break;
       case 2:for(int i=0;i<N;i++)Bench.cpu();break;
       default:for(int i=0;i<N;i++)k.log.beat();
    }
    return System.nanoTime()-t;
 }
 private static long single(Loops m)throws Fail{
    m.refill();long t=System.nanoTime(),bad=0;
    for(int y=0;y<Loops.ROWS;y++){int at=y*Loops.LINE;bad|=Bench.look(m.work,Loops.SIZE,at,Loops.LINE,m.work,Loops.SIZE,at,Loops.LINE,Loops.WIDE,1,m.table(0),Bench.TABLE,y,0,0);}
    t=System.nanoTime()-t;good(bad,"One row");return t;
 }
}
