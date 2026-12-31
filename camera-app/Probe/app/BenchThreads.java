// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** B8: the look on several cores as in Pieces, and beside it a thread on core 3 that stands in for the one that hears the button. */
final class BenchThreads extends Measure {
 /** Rows of one run, and of one with presses. */
 private static final int RUN=1536,LONG=4096;
 private static final int[] JOBS={8,16,32};
 /** Threads, rows in a job, 1 for the best loop. The first is what the app does now. */
 private static final int[][] CREWS={{3,32,0},{2,32,0},{1,32,0},{1,32,1},{2,8,1},{2,16,1},{2,32,1},{3,8,1},{3,16,1},{3,32,1}};
 BenchThreads(){super("B8","Cores, jobs and the button",'M',40,"B5");}
 int cores(){return BUTTON;}
 String decides(){return "How many rows a job should have. Fewer only when the button is heard earlier and the look needs less than 1% more time.";}
 void measure(Kit k)throws Throwable{
    Loops m=new Loops(k,2);
    try{
       // The strip stays as it is and the look goes to another place, because every row is done several times.
       List<Way> l=new ArrayList<Way>();l.add(Way.TODAY);l.addAll(Way.best(k.journal.read(),"B7","B6","B5"));
       l=m.right(this,l);k.need(l.size()>1,"No other way is left");m.strip(1);
       Way[] way={l.get(0),l.get(1)};k.note("Best loop: "+way[1].name());
       Late idle=new Late();for(int i=0;i<50;i++){pace(k);idle.nap();}
       k.put("button without a look is late by",idle);
       Times t=new Times(CREWS.length);Late[] late=new Late[CREWS.length];for(int i=0;i<late.length;i++)late[i]=new Late();
       for(int round=0;round<Times.ROUNDS;round++){
          for(int i=0;i<CREWS.length;i++){
             int j=Times.order(round,i,CREWS.length);int[] c=CREWS[j];pace(k);
             Crew w=new Crew(k,m,way[c[2]],c[0],c[1],RUN);while(w.busy())late[j].nap();t.add(j,w.end());
          }
          k.note("Round "+(round+1)+" of "+Times.ROUNDS);
       }
       for(int j=0;j<CREWS.length;j++){int[] c=CREWS[j];k.put(c[0]+(c[0]==1?" thread":" threads")+", jobs of "+c[1]+", "+way[c[2]].name(),t.text(j)+" / button late by "+late[j]);}
       // A half press: how long until nobody works on the button's core.
       Late[] free=new Late[JOBS.length];for(int i=0;i<free.length;i++)free[i]=new Late();
       for(int round=0;round<2;round++)for(int i=0;i<JOBS.length;i++){
          int j=Times.order(round,i,JOBS.length);pace(k);
          Crew w=new Crew(k,m,way[1],3,JOBS[j],LONG);while(w.busy())w.press(free[j]);w.end();
       }
       int last=CREWS.length-1;
       for(int j=0;j<JOBS.length;j++){
          k.put("jobs of "+JOBS[j]+", core 3 is free after",free[j]);
          int at=last-JOBS.length+1+j;
          if(at<last)k.note("Jobs of "+JOBS[j]+" instead of 32: time "+String.format(Locale.US,"%+.1f",100.0*t.median(at)/t.median(last)-100)+"%. Button late by at most "+late[at].worst()+" ms, was "+late[last].worst()+". Its core free after at most "+free[j].worst()+" ms, was "+free[JOBS.length-1].worst());
       }
    }finally{m.close();}
 }
 /** How late something was. */
 private static final class Late {
    private final ArrayList<Long> all=new ArrayList<Long>();private int next=1;
    /** Sleeps for 3 to 18 ms, and notes how much longer it took. */
    void nap(){next=next*1103515245+12345;int ms=3+(next>>>16&15);long t=System.nanoTime();Guard.nap(ms);add(System.nanoTime()-t-ms*1000000L);}
    void add(long ns){all.add(ns);}
    String worst(){return all.isEmpty()?"-":String.format(Locale.US,"%.1f",Collections.max(all)/1e6);}
    public String toString(){
       if(all.isEmpty())return "never asked";
       ArrayList<Long> l=new ArrayList<Long>(all);Collections.sort(l);return String.format(Locale.US,"%.2f ms, worst %.2f, of %d",l.get(l.size()/2)/1e6,l.get(l.size()-1)/1e6,l.size());
    }
 }
 /** The threads of one run. */
 private static final class Crew {
    private final AtomicInteger next=new AtomicInteger();private final Thread[] all;private final long[] left;private final int rows;
    private final Throwable[] bad=new Throwable[1];private final long start=System.nanoTime();private long over;
    /** The third core may be used. */
    private volatile boolean third;
    Crew(final Kit k,final Loops m,final Way w,int threads,final int job,final int rows){
       this.rows=rows;third=threads==3;all=new Thread[threads];left=new long[threads];
       for(int i=0;i<threads;i++){final int me=i;all[i]=new Thread("ProbeLook"){public void run(){
          try{android.os.Process.setThreadPriority(4);work(k,m,w,me,job);}catch(Throwable e){synchronized(bad){bad[0]=e;}}
          synchronized(bad){over=Math.max(over,System.nanoTime());}
       }};all[i].start();}
    }
    private boolean done(){synchronized(bad){return bad[0]!=null||next.get()>=rows;}}
    private void work(Kit k,Loops m,Way w,int me,int job)throws Exception{
       int cores=0;
       for(;;){
          int want=third?THREE:TWO;
          if(want!=cores){Bench.cores(want);cores=want;if(want==TWO)synchronized(left){left[me]=System.nanoTime();}}
          if(me==2&&!third&&!done()){Thread.sleep(1);continue;}
          if(done()||k.stopped())return;
          int y=next.getAndAdd(job);if(y>=rows)return;
          int at=y%Loops.ROWS*Loops.LINE;
          good(Bench.look(m.pure,Loops.SIZE,at,Loops.LINE,m.work,Loops.SIZE,at,Loops.LINE,Loops.WIDE,job,m.table(w),Bench.TABLE,y,w.how,w.chunk),w.name());k.beat();
       }
    }
    boolean busy(){for(Thread t:all)if(t.isAlive())return true;return false;}
    /** Takes core 3 away, and notes when the last of the three had left it. */
    void press(Late free){
       Guard.nap(20);
       long at=System.nanoTime(),last=0;third=false;
       while(last==0&&busy()){Guard.nap(1);synchronized(left){last=Long.MAX_VALUE;for(long x:left)last=Math.min(last,x);}if(last<at)last=0;}
       if(last!=0){synchronized(left){for(long x:left)last=Math.max(last,x);}free.add(last-at);}
       Guard.nap(15);third=true;
    }
    /** The time of the run in ns, after all threads have ended. */
    long end()throws Exception{
       for(Thread t:all)t.join();
       if(bad[0]!=null)throw bad[0] instanceof Fail?(Fail)bad[0]:new java.io.IOException(Trace.why(bad[0]));return over-start;
    }
 }
}
