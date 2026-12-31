// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;

/** Tests on the PC what the B tests keep in the journal for each other and for D and P, and the order in which they measure. */
public final class WayTest {
 private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 private static Journal journal(String folder)throws IOException{
    return new Journal(new File(folder),"aaaaaaaa",new Journal.Clock(){public long now(){return 1;}});
 }
 public static void main(String[] a)throws Exception{
    Journal j=journal(a[0]);
    check(Way.best(j.read(),"B7","B6","B5").isEmpty()&&Way.out(j.read())==0,"nothing found yet");
    List<Way> l=Arrays.asList(new Way(22,Way.WHOLE).scored(913),new Way(20,Way.WHOLE).scored(921),new Way(4,Way.WHOLE).scored(1002));
    j.put("STEP","B5",Way.record(l));j.put("STEP","B5","strip 3");j.put("STEP","B6",Way.record(l.subList(1,2)));j.put("STEP","B6","BESTS 1/2:3");
    j.put("STEP","B3",Way.wrong(0x80000004));j.put("STEP","B4","OUT 0");j=journal(a[0]);
    List<Way> b=Way.best(j.read(),"B5");
    check(b.size()==2&&b.get(0).how==22&&b.get(0).chunk==Way.WHOLE&&b.get(0).score==913&&b.get(1).how==20,"the two best");
    check(Way.best(j.read(),"B7","B6","B5").size()==1&&Way.best(j.read(),"B7").isEmpty(),"the latest test that found something");
    check(Way.out(j.read())==0x80000004,"ways that are out");
    j.put("STEP","B5",Way.record(new ArrayList<Way>(l.subList(2,3))));check(Way.best(j.read(),"B5").get(0).score==1002,"a second run counts");
    check(Way.record(Arrays.asList(new Way(31,1536).scored(12345),new Way(31,Way.WHOLE).scored(12345))).length()<80,"fits into a record");
    HashSet<String> names=new HashSet<String>();for(int how=0;how<Bench.WAYS;how++)for(int c:new int[]{1536,Way.WHOLE})check(names.add(new Way(how,c).name()),"name of "+how);
    check(Way.TODAY.name().equals("today")&&new Way(22,1536).name().equals("ready+short+ahead4 in 1536"),"names");
    check(Way.allowed(0,1536)&&!Way.allowed(0,6000)&&Way.allowed(4,6000)&&Way.allowed(0,0),"columns");
    for(int n=1;n<12;n++)for(int round=0;round<Times.ROUNDS;round++){
       HashSet<Integer> seen=new HashSet<Integer>();for(int i=0;i<n;i++)seen.add(Times.order(round,i,n));
       check(seen.size()==n&&Collections.min(seen)==0&&Collections.max(seen)==n-1,"every thing once in a round");
    }
    check(Times.order(0,0,3)!=Times.order(1,0,3),"the first one changes");
    Times t=new Times(2);for(long ns:new long[]{5000000,1000000,9000000,2000000,3000000})t.add(1,ns);
    check(!t.has(0)&&t.median(1)==3000000&&t.worst(1)==9000000&&t.text(1).equals("3.00 ms, worst 9.00")&&t.each(1,1000).equals("3000.0 ns, worst 9000.0"),"median and worst");
    System.out.println("Umbra Probe: what the B tests hand on is right");
 }
}