// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** One way to do the look on the rows of a photo, with the numbers that Bench.look() takes. What the B tests find out is kept in the
    journal, because each start of a stage is a new process. D and P read it there as well: best() and out(). The benchmark library only
    runs a way that was checked in the same process, see Bench.check(). No Android classes, tested on the PC. */
final class Way {
 /** Whole rows. */
 static final int WHOLE=Bench.WIDEST;
 /** The app's loop as it is, with its clock calls. */
 static final Way TODAY=new Way(0,0,1000);
 private static final String BEST="BEST",OUT="OUT ";
 final int how,chunk;
 /** Its time in thousandths of today's loop, on the strip where it does worst. Below 1000 it is faster on all three. */
 final int score;
 Way(int how,int chunk){this(how,chunk,0);}
 private Way(int how,int chunk,int score){this.how=how;this.chunk=chunk;this.score=score;}
 Way scored(int thousandths){return new Way(how,chunk,thousandths);}
 /** The app's loop begins its pattern anew in each column, so it takes only columns where that is right. */
 static boolean allowed(int how,int chunk){return how!=0||chunk==0||chunk>=WHOLE||chunk%256==0;}
 boolean tiled(){return (how&Bench.TILED)!=0;}
 String name(){
    StringBuilder s=new StringBuilder(how==0?chunk==0?"today":"plain":"");
    if((how&Bench.READY)!=0)s.append("ready+");
    if((how&Bench.SHORT)!=0)s.append("short+");
    if((how&3)!=0)s.append("ahead").append(2*(how&3)).append('+');
    if(tiled())s.append("tiled+");
    if(s.charAt(s.length()-1)=='+')s.setLength(s.length()-1);
    if(chunk>0&&chunk<WHOLE)s.append(" in ").append(chunk);
    return s.toString();
 }

 // The journal.
 /** The two best ways other than today's loop, as a STEP of the test that found them. */
 static String record(List<Way> l){
    StringBuilder s=new StringBuilder(BEST);
    for(Way w:l.subList(0,Math.min(2,l.size())))s.append(' ').append(w.how).append('/').append(w.chunk).append(':').append(w.score);
    return s.toString();
 }
 /** What the first of these tests found that has found anything, best first, or an empty list. For D and P: "B7","B6","B5". */
 static List<Way> best(List<Journal.Rec> all,String... tests){
    ArrayList<Way> l=new ArrayList<Way>();
    for(String t:tests){
       String s=last(all,t,BEST+" ");if(s==null)continue;
       for(String x:s.trim().split(" ")){String[] n=x.split("[/:]");l.add(new Way(Integer.parseInt(n[0]),Integer.parseInt(n[1]),Integer.parseInt(n[2])));}
       return l;
    }
    return l;
 }
 /** Bit n stands for how=n: a byte was wrong there once. */
 static String wrong(int bits){return OUT+Integer.toHexString(bits);}
 static int out(List<Journal.Rec> all){String s=last(all,"B3",OUT);return s==null?0:(int)Long.parseLong(s.trim(),16);}
 private static String last(List<Journal.Rec> all,String test,String begin){
    String s=null;for(Journal.Rec r:all)if(r.tag.equals("STEP")&&r.test.equals(test)&&r.text.startsWith(begin))s=r.text.substring(begin.length());
    return s;
 }
}
