// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** The built-in looks on the PC, with the very files that go into the app. The arguments are an empty folder and the packed looks. */
public final class BuiltinTest {
 private static File base,packed;private static int folders;
 private static final long ROOM=1L<<30;
 private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 /** A card with an empty folder UMBRA. */
 private static File card(){File f=new File(base,"CARD"+folders++);check(new File(f,"UMBRA").mkdirs(),"folder "+f);return f;}
 private static class Packed extends Builtin.Source {
    int beats,most=Integer.MAX_VALUE;String damaged="";
    InputStream open(String name)throws IOException{
       byte[] b=Files.readAllBytes(new File(packed,name).toPath());
       if(damaged.equals("cut "+name))b=Arrays.copyOf(b,b.length/2);else if(damaged.equals("flip "+name))b[b.length/2]^=1;
       return new ByteArrayInputStream(b);
    }
    boolean ends(){return beats>=most;}
    void beat(){beats++;}
 }
 private static String fails(Packed p,File card,long free){
    try{Builtin.copy(p,new File(card,"UMBRA"),free);return "";}catch(IOException e){return String.valueOf(e.getMessage());}
 }
 private static List<String> there(File card){List<String> l=new ArrayList<String>(Arrays.asList(new File(card,"UMBRA").list()));Collections.sort(l);return l;}
 public static void main(String[] a)throws Exception{
    base=Files.createTempDirectory(new File(a[0]).toPath(),"looks").toFile();packed=new File(a[1]);
    List<String> names=new ArrayList<String>();for(String s:Files.readAllLines(new File(packed,"LIST.TXT").toPath()))names.add(s.split(" ")[0]);
    List<String> sorted=new ArrayList<String>(names);Collections.sort(sorted);
    check(names.contains(Builtin.FIRST),"the first look is there");for(String n:names)check(n.matches("[A-Z0-9]{1,8}[.](ALR|ALD|ALT)"),"name "+n);

    // A card without a folder, and one without a look.
    File c=card();check(Builtin.none(new File(base,"NOTHING"))&&Builtin.none(c),"no look yet");
    Packed all=new Packed();Builtin.copy(all,new File(c,"UMBRA"),ROOM);
    check(there(c).equals(sorted),"files "+there(c));check(!Builtin.none(c)&&all.beats>100,"looks and signs of life "+all.beats);
    List<String[]> bad=new ArrayList<String[]>();List<LookFile> looks=LookFile.list(new File(c,"UMBRA"),null,bad);
    check(bad.isEmpty()&&looks.size()==names.size()/3,"every look can be used");
    for(LookFile l:looks){
       boolean fixed=l.fileName.equals(Builtin.FIRST);
       check(l.noRaw==null&&l.live(null)!=null&&l.white==(fixed?5500:0)&&l.whites.size()==(fixed?1:9),l.fileName+" white="+l.white+" RAW tables="+l.whites);
    }
    // The second time nothing is written.
    Packed again=new Packed();check(Builtin.copy(again,new File(c,"UMBRA"),0x7fffffffL).length()==0&&again.beats==0,"copied twice");

    // A file that is there stays as it is, also when it is damaged. Its look is left out then.
    c=card();File own=new File(c,"UMBRA/"+Builtin.FIRST);Files.write(own.toPath(),new byte[]{1,2,3});Files.write(new File(c,"UMBRA/OTHER.ALT").toPath(),new byte[9]);
    check(Builtin.none(c),"damaged looks do not count");Builtin.copy(new Packed(),new File(c,"UMBRA"),ROOM);
    check(Arrays.equals(Files.readAllBytes(own.toPath()),new byte[]{1,2,3})&&there(c).size()==2+names.size()-3,"left alone "+there(c));

    // Cut off after the first file: it is kept, and the next start adds the rest. What a cut-off copy left behind is replaced.
    c=card();Files.copy(new File(base,"CARD0/UMBRA/"+names.get(0)).toPath(),new File(c,"UMBRA/"+names.get(0)).toPath());Files.write(new File(c,"UMBRA/"+Builtin.PART).toPath(),new byte[5000000]);
    check(!Builtin.copy(new Packed(),new File(c,"UMBRA"),ROOM).contains(names.get(0))&&there(c).equals(sorted),"the rest "+there(c));
    check(LookFile.open(new File(c,"UMBRA/"+Builtin.FIRST)).noRaw==null,"the kept file fits");

    // Too little room, the app closes in the middle, damaged files in the app, a place that cannot be written.
    c=card();check(fails(new Packed(),c,Builtin.SPARE+1000).contains("The card has only")&&there(c).isEmpty(),"full card "+there(c));
    Packed ends=new Packed();ends.most=3;check(fails(ends,c,ROOM).equals("Stopped")&&there(c).isEmpty(),"closed "+there(c));
    for(String how:new String[]{"cut ","flip "}){Packed p=new Packed();p.damaged=how+names.get(0)+".PACK";check(fails(p,c,ROOM).length()>0&&there(c).isEmpty(),how+there(c));}
    File locked=new File(base,"LOCKED");Files.write(locked.toPath(),new byte[1]);boolean no=false;try{Builtin.copy(new Packed(),locked,ROOM);}catch(IOException e){no=true;}
    check(no&&Builtin.none(c),"a place that cannot be written");
    System.out.println("PASS built-in looks "+names);
 }
}
