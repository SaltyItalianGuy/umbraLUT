// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** B4: whether times from the probe's library say anything about the app's. */
final class BenchSame extends Measure {
 BenchSame(){super("B4","The app's library against the probe's",'M',25,"B3");}
 String decides(){return "Whether the two libraries can be compared: the same loop has to take the same time in both, within 3%.";}
 void measure(Kit k)throws Throwable{
    Loops m=new Loops(k,1);long q=0;
    try{
       m.right(this,Collections.singletonList(Way.TODAY));q=Direct.pretend(m.work,Loops.SIZE);
       int off=0;
       for(int s=0;s<Loops.STRIPS.length;s++){
          m.strip(s);Times t=new Times(2);long[] parts=new long[3],sum=new long[2];
          for(int round=0;round<Times.ROUNDS;round++)for(int i=0;i<2;i++){
             int j=Times.order(round,i,2);pace(k);m.refill();
             long at=System.nanoTime(),r=0;boolean ok=true;
             if(j==0)ok=Direct.rows(q,0,Loops.LINE,q,0,Loops.LINE,Loops.WIDE,Loops.ROWS,m.table(0),0,Loops.KIND,7,2,true,parts);
             else r=Bench.look(m.work,Loops.SIZE,0,Loops.LINE,m.work,Loops.SIZE,0,Loops.LINE,Loops.WIDE,Loops.ROWS,m.table(0),Bench.TABLE,0,0,0);
             at=System.nanoTime()-at;k.need(ok,"The app's loop was refused");good(r,"The probe's loop");t.add(j,at);
             if(round==0)sum[j]=good(Bench.sum(m.work,Loops.SIZE,0,Loops.SIZE),"Sum");
          }
          k.need(sum[0]==sum[1],"The two libraries give different bytes");
          int of=(int)(1000*t.median(1)/t.median(0));if(Math.abs(of-1000)>Math.abs(off))off=of-1000;
          k.put(Loops.STRIPS[s],"app "+t.text(0)+" / probe "+t.text(1)+", "+of);
          long all=Math.max(1,parts[0]+parts[1]+parts[2]);
          k.put(Loops.STRIPS[s]+" in the app",String.format(Locale.US,"read %d%%, look %d%%, write %d%%",100*parts[0]/all,100*parts[1]/all,100*parts[2]/all));
       }
       String s="At most "+String.format(Locale.US,"%.1f",Math.abs(off)/10.0)+"% apart";k.note(s);
       k.need(Math.abs(off)<=30,s+", so the libraries cannot be compared");
    }finally{if(q!=0)Direct.unmap(q);m.close();}
 }
}
