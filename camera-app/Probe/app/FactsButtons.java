// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.os.SystemClock;
import android.view.KeyEvent;
import java.util.*;

/** F19: what each button and dial sends. No camera is open, so the shutter button does nothing. */
final class FactsButtons extends Test {
 private static final int MENU=514,QUIET=20000;
 FactsButtons(){super("F19","Buttons",'R',FACTS,0,30);}
 String decides(){return "The code of every button, and how late the app hears it.";}
 /** Filled on the screen's thread, read on the test's. */
 static final class Heard {
    static final class Sum{int downs,ups,repeats;long late;}
    final TreeMap<Integer,Sum> sums=new TreeMap<Integer,Sum>();
    private final ArrayDeque<String> lines=new ArrayDeque<String>();private int menu;private boolean over;
    /** scan stands for a button. One without a scan code goes under its key code, as a number below zero. */
    synchronized void add(int scan,int key,boolean down,int repeat,long late){
       int c=scan!=0?scan:-key;Sum s=sums.get(c);if(s==null)sums.put(c,s=new Sum());
       if(!down)s.ups++;else if(repeat>0)s.repeats++;else s.downs++;
       s.late=Math.max(s.late,late);lines.add("scan="+scan+" key="+key+(down?" down":" up")+" repeat="+repeat+" late ms="+late);
       if(scan!=MENU&&key!=KeyEvent.KEYCODE_MENU)menu=0;
       else if(down&&repeat==0)menu++;
       // Ends when it is let go: the next test must not hear a MENU that is still held.
       else if(!down&&menu>=2)over=true;
    }
    synchronized String next(){return lines.poll();}
    /** MENU was pressed twice, with nothing between. */
    synchronized boolean over(){return over;}
 }
 void run(final Kit k)throws Throwable{
    final Heard heard=new Heard();
    k.keys(new Kit.Keys(){public boolean key(KeyEvent e){
       heard.add(e.getScanCode(),e.getKeyCode(),e.getAction()==KeyEvent.ACTION_DOWN,e.getRepeatCount(),SystemClock.uptimeMillis()-e.getEventTime());
       // All of them. Left alone, the mode dial and PLAY close the app.
       return true;
    }});
    k.screen.ask("Press each button once, half and full press too, and turn each dial. MENU twice ends it, or 20 seconds without a press.","MENU twice: done");
    try{
       int n=0;
       for(long last=Shooter.now();!heard.over()&&Shooter.now()-last<QUIET;Guard.nap(50)){
          k.check();
          for(String s;(s=heard.next())!=null;last=Shooter.now())if(n++<800){k.put("button",s);k.screen.note(s);}
       }
    }finally{k.keys(null);k.screen.ask(null,null);}
    int unknown=0;
    synchronized(heard){
       for(Map.Entry<Integer,Heard.Sum> e:heard.sums.entrySet()){
          Heard.Sum s=e.getValue();boolean known=Facts.known(e.getKey());if(!known)unknown++;
          k.put("sum "+e.getKey(),"down="+s.downs+" up="+s.ups+" repeats="+s.repeats+" latest ms="+s.late+(known?"":" not in the notes"));
       }
       k.note(heard.sums.size()+" different codes, "+unknown+" of them not in the notes");
       k.need(!heard.sums.isEmpty(),"No button was pressed");
    }
 }
}
