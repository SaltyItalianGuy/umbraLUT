// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** Every order of events around one promised photo, without a camera. */
public final class PromiseTest {
 private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 private static final class Sony implements Promise.Sony {
    final StringBuilder seen=new StringBuilder();int refuse;boolean valid=true,storeFails;volatile boolean slow;
    public boolean valid(Object raw){return valid;}
    public Object develop(Object raw)throws Exception{seen.append("develop ");if(refuse-->0)throw new Exception("refused");return "image";}
    public void store(Object image)throws Exception{if(slow)Thread.sleep(200);seen.append("store ");if(storeFails)throw new Exception("store");}
    public void drop(Object raw){seen.append("drop ");}
 }
 private static int runs;
 private static Promise promise(Sony s,final Throwable bad){return new Promise(s,new Promise.Step(){public void run(Object i)throws Throwable{runs++;if(bad!=null)throw bad;}});}
 private static void is(Sony s,Promise p,String seen,Promise.State state,String what){check(s.seen.toString().equals(seen)&&p.state()==state,what+": "+s.seen+p.state());}
 public static void main(String[] a)throws Exception{
    Sony s=new Sony();Promise p=promise(s,null);p.ask();p.arrived("raw");is(s,p,"develop store ",Promise.State.SAVED,"normal");
    // Whatever the step throws, the photo is saved once.
    for(Throwable t:new Throwable[]{new Fail("x"),new Stopped(),new java.io.IOException("card"),new OutOfMemoryError(),new UnsatisfiedLinkError(),new StackOverflowError()}){
       s=new Sony();p=promise(s,t);p.ask();p.arrived("raw");is(s,p,"develop store ",Promise.State.SAVED,""+t);check(p.wrong==t&&p.lost==null,"kept "+t);
    }
    s=new Sony();s.refuse=1;p=promise(s,null);p.ask();p.arrived("raw");is(s,p,"develop develop store ",Promise.State.SAVED,"developed at the second try");
    s=new Sony();s.refuse=1;s.valid=false;runs=0;p=promise(s,null);p.ask();p.arrived("raw");is(s,p,"develop drop ",Promise.State.LOST,"undeveloped photo is gone");check(runs==0&&p.lost!=null,"no step without a photo");
    s=new Sony();s.refuse=9;p=promise(s,null);p.ask();p.arrived("raw");is(s,p,"develop develop drop ",Promise.State.LOST,"not more than two tries");
    s=new Sony();s.storeFails=true;p=promise(s,null);p.ask();p.arrived("raw");is(s,p,"develop store ",Promise.State.LOST,"a failed save is not made again");
    p.arrived("raw");is(s,p,"develop store drop ",Promise.State.LOST,"a second photo gets no save");
    s=new Sony();p=promise(s,null);p.arrived("raw");is(s,p,"drop ",Promise.State.NEW,"not asked for");
    boolean no=false;p.ask();try{p.ask();}catch(IllegalStateException e){no=true;}check(no,"asked twice");
    p.arrived(null);check(p.flying(),"nothing came");
    p.giveUp();p.arrived("raw");is(s,p,"drop drop ",Promise.State.LOST,"after closing gave up");
    // The camera closes while the photo is on its way, and again while it is being saved.
    s=new Sony();s.slow=true;p=promise(s,null);p.ask();final Promise q=p;
    Thread t=new Thread(){public void run(){try{Thread.sleep(100);}catch(InterruptedException e){}q.arrived("raw");}};t.start();
    long end=System.nanoTime()+3000000000L;while(p.flying()&&System.nanoTime()<end)p.await(50);p.giveUp();p.finish();is(s,p,"develop store ",Promise.State.SAVED,"closing waits");t.join();
    System.out.println("Umbra Probe: one save for each promise");
 }
}