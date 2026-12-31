// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.Arrays;

/** F17: which file names the card takes, and what can be done with a file. Only with files of its own, which it removes. */
final class FactsFiles extends Test {
 FactsFiles(){super("F17","Names of files",'W',FACTS,0,6);}
 String decides(){return "How an app has to name its files, and whether one can be read while it is written.";}
 private static String read(File f){
    try{
       FileInputStream in=new FileInputStream(f);int n=0,x;byte[] b=new byte[8192];try{while((x=in.read(b))>0)n+=x;}finally{in.close();}return "bytes="+n;
    }catch(IOException e){return "refused, "+Trace.why(e);}
 }
 void run(Kit k)throws Throwable{
    File second=Sd.folder(k.card.root,k.card.volume,0,ProbeScreen.FOLDER+"/TRY"),a=new File(k.folder,"ABCDEFGH.TMP"),b=new File(k.folder,"HGFEDCBA.TMP"),c=new File(second,"ABCDEFGH.TMP");
    clear(second,a,b);
    try{
       if(!a.createNewFile())throw new IOException("Cannot make "+a.getName());
       FileOutputStream o=new FileOutputStream(a);
       try{o.write(new byte[65536]);k.put("read while it is open",read(a));o.getFD().sync();String s=read(a);k.put("read after sync",s);k.note("Reading an open file: "+s);}finally{o.close();}
       k.put("read after close",read(a));
       boolean r=a.renameTo(b);k.put("new name in the folder",Facts.yes(r)+", there: "+Facts.yes(b.isFile())+" bytes="+b.length());k.note("New name in the same folder: "+Facts.yes(r&&b.isFile()));
       r=(b.isFile()?b:a).renameTo(c);k.put("into another folder",Facts.yes(r)+", there: "+Facts.yes(c.isFile())+" bytes="+c.length());k.note("Into another folder: "+Facts.yes(r&&c.isFile()));
       clear(second,a,b);
       // The names the a7 is known to dislike. Elsewhere nobody knows what they do.
       if(Body.a7()){name(k,second,"9 characters","ABCDEFGHI.TMP");name(k,second,"small letters","qrstuvwx.tmp");name(k,second,"two dots","ABC.DEF.TMP");name(k,second,"a space","AB CD.TMP");}
    }finally{clear(second,a,b);second.delete();k.put("all removed",Facts.yes(!a.exists()&&!b.exists()&&!second.exists()));}
 }
 private static void name(Kit k,File dir,String what,String name)throws Exception{
    k.check();k.step("file name with "+what);File f=new File(dir,name);String s;
    try{s=f.createNewFile()?"taken, listed as "+Arrays.toString(dir.list()):"was already there";}catch(IOException e){s="refused, "+Trace.why(e);}
    k.put(what,s);k.note("Name with "+what+": "+s);clear(dir);
 }
 /** Everything in the folder TRY, which only this test uses, and the given files. */
 private static void clear(File dir,File... own){
    String[] l=dir.list();if(l!=null)for(String n:l)new File(dir,n).delete();
    for(File f:own)f.delete();
 }
}
