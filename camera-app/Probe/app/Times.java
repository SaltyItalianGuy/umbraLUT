// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.util.*;

/** The times of several things that are compared, in ns. Each is measured ROUNDS times, in an order that changes, so that none always comes
    first or always follows the same one. No Android classes, tested on the PC. */
final class Times {
 static final int ROUNDS=5;
 private final ArrayList<ArrayList<Long>> all=new ArrayList<ArrayList<Long>>();
 Times(int things){for(int i=0;i<things;i++)all.add(new ArrayList<Long>());}
 /** Which of n things comes at place i of a round. */
 static int order(int round,int i,int n){int k=(i+round)%n;return (round&1)==0?k:n-1-k;}
 void add(int thing,long ns){all.get(thing).add(ns);}
 boolean has(int thing){return !all.get(thing).isEmpty();}
 long median(int thing){ArrayList<Long> l=new ArrayList<Long>(all.get(thing));Collections.sort(l);return l.get(l.size()/2);}
 long worst(int thing){return Collections.max(all.get(thing));}
 /** In ms. */
 String text(int thing){return String.format(Locale.US,"%.2f ms, worst %.2f",median(thing)/1e6,worst(thing)/1e6);}
 /** For one of n equal things that were timed together. */
 String each(int thing,int n){return String.format(Locale.US,"%.1f ns, worst %.1f",(double)median(thing)/n,(double)worst(thing)/n);}
}
