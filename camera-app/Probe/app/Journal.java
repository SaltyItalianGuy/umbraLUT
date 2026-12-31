// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;
import java.util.zip.CRC32;

/** UPROBE/JOURnnnn.TXT: what the probe was about to do. A record is on the card before put() comes back, so after a freeze the
    last one says where it was. The file gets its full size first and is closed after every record. No Android classes, tested on the PC. */
final class Journal {
 static final int SIZE=128,COUNT=1024;
 /** A new file begins when fewer records than this are left at the start. */
 private static final int LOW=100;
 static final String[] TAGS={"BEGIN","STEP","END","FAIL","SKIP","PAUSE","WATCH","CRASH"};
 /** With a last sign of life older than this, a pause counts as a hang. A refused createBuffer already takes 5 s. */
 static final long HANG=6000;
 static final String UNKNOWN="--------";
 interface Clock{long now();}
 static final class Rec{int seq;String boot,tag,test,text;long elapsed;}
 private final File dir;private final String boot;private final Clock clock;
 private File file;private int number,slot,seq;
 /** boot: the first 8 characters of this start's id, or null when the camera has none. */
 Journal(File dir,String boot,Clock clock)throws IOException{
    this.dir=dir;this.boot=boot==null?UNKNOWN:clean(boot,8);this.clock=clock;
    for(Rec r:read())seq=r.seq+1;
    File[] all=files();
    if(all.length>0){
       file=all[all.length-1];number=number(file);
       byte[] b=content(file);slot=b.length/SIZE;
       while(slot>0&&blank(b,(slot-1)*SIZE))slot--;
       if(b.length<SIZE*COUNT||COUNT-slot<LOW)file=null;
    }
    if(file==null)next();
 }
 private static int number(File f){return Integer.parseInt(f.getName().substring(4,8));}
 private File[] files(){
    File[] f=dir.listFiles(new FilenameFilter(){public boolean accept(File d,String n){return n.matches("JOUR[0-9]{4}\\.TXT");}});
    if(f==null)return new File[0];
    Arrays.sort(f,new Comparator<File>(){public int compare(File a,File b){return number(a)-number(b);}});return f;
 }
 private void next()throws IOException{
    while(++number<10000){
       File f=new File(dir,String.format(Locale.US,"JOUR%04d.TXT",number));
       if(!f.createNewFile())continue;
       byte[] b=new byte[SIZE*COUNT];Arrays.fill(b,(byte)' ');
       FileOutputStream o=new FileOutputStream(f);try{o.write(b);o.getFD().sync();}finally{o.close();}
       file=f;slot=0;return;
    }
    throw new IOException("No free journal name");
 }
 private static boolean blank(byte[] b,int at){for(int i=0;i<SIZE;i++)if(b[at+i]!=' ')return false;return true;}
 private static byte[] content(File f)throws IOException{
    byte[] b=new byte[(int)Math.min(f.length(),SIZE*COUNT)];
    DataInputStream in=new DataInputStream(new FileInputStream(f));try{in.readFully(b);}finally{in.close();}return b;
 }
 private static String clean(String s,int most){
    StringBuilder o=new StringBuilder();
    for(int i=0;i<s.length()&&o.length()<most;i++){char c=s.charAt(i);o.append(c<' '||c>'~'?' ':c==';'?',':c);}
    return o.toString();
 }
 private static String crc(String s)throws IOException{
    CRC32 c=new CRC32();c.update(s.getBytes("US-ASCII"));return String.format(Locale.US,"%08x",c.getValue());
 }
 private byte[] record(String rest)throws IOException{
    String head=String.format(Locale.US,"%04d;",seq)+rest;head=head.substring(0,Math.min(head.length(),SIZE-11));
    StringBuilder s=new StringBuilder(head).append(';').append(crc(head));
    while(s.length()<SIZE-2)s.append(' ');
    return s.append("\r\n").toString().getBytes("US-ASCII");
 }
 /** Comes back only when the record is on the card. A text that is too long is cut. */
 synchronized void put(String tag,String test,String text)throws IOException{
    if(!Arrays.asList(TAGS).contains(tag))throw new IllegalArgumentException(tag);
    String rest=String.format(Locale.US,"%s;%09d;%s;%s;%s",boot,clock.now(),tag,clean(test,16),clean(text,SIZE));
    byte[] old=new byte[SIZE];
    for(;;){
       if(slot>=COUNT)next();
       RandomAccessFile f=new RandomAccessFile(file,"rw");
       try{
          // The other process may have written since this one looked.
          f.seek(slot*SIZE);f.readFully(old);
          if(blank(old,0)){f.seek(slot*SIZE);f.write(record(rest));f.getFD().sync();slot++;seq++;return;}
          Rec r=parse(old,0);if(r!=null)seq=r.seq+1;
          slot++;
       }finally{f.close();}
    }
 }
 private static Rec parse(byte[] b,int at)throws IOException{
    String s=new String(b,at,SIZE,"US-ASCII").trim();int end=s.lastIndexOf(';');
    if(end<0||!crc(s.substring(0,end)).equals(s.substring(end+1)))return null;
    String[] a=s.substring(0,end).split(";",6);if(a.length<6)return null;
    Rec r=new Rec();r.seq=Integer.parseInt(a[0]);r.boot=a[1];r.elapsed=Long.parseLong(a[2]);r.tag=a[3];r.test=a[4];r.text=a[5];return r;
 }
 /** All records of all files, oldest first. A torn one is left out. */
 synchronized List<Rec> read()throws IOException{
    ArrayList<Rec> l=new ArrayList<Rec>();
    for(File f:files()){byte[] b=content(f);for(int at=0;at+SIZE<=b.length;at+=SIZE){if(blank(b,at))break;Rec r=parse(b,at);if(r!=null)l.add(r);}}
    return l;
 }
 /** The number the next record gets. A stage runs only when nothing was written since it was asked for. */
 static int after(List<Rec> all){return all.isEmpty()?0:all.get(all.size()-1).seq+1;}
 /** What the last run left open, or null. */
 static Rec open(List<Rec> all){
    Rec r=null;
    for(Rec x:all)if(x.tag.equals("BEGIN"))r=x;else if(r!=null&&x.test.equals(r.test)&&(x.tag.equals("END")||x.tag.equals("FAIL")||x.tag.equals("SKIP")))r=null;
    return r;
 }
 /** What happened to a test that was left open, in the words for the screen. Plan knows them too. A pause only excuses the step that
    was open then: a later one may have frozen after all, and leaving a harmless test out costs less than freezing again. */
 String verdict(List<Rec> all,Rec open){
    String step="the start";Rec watch=null,crash=null,pause=null,last=open;
    for(Rec x:all)if(x.seq>open.seq&&x.test.equals(open.test)){
       last=x;
       if(x.tag.equals("STEP")){step=x.text;pause=null;}else if(x.tag.equals("WATCH"))watch=x;else if(x.tag.equals("CRASH"))crash=x;else if(x.tag.equals("PAUSE"))pause=x;
    }
    if(watch!=null)return Plan.HUNG+" at "+step+", the app closed itself";
    if(crash!=null)return Plan.ERROR+" at "+step+": "+crash.text;
    if(pause!=null)return quiet(pause.text)<HANG?Plan.INTERRUPTED+" at "+step:Plan.PROBABLY+" at "+step;
    boolean same=boot.equals(last.boot)&&(!boot.equals(UNKNOWN)||clock.now()>=last.elapsed);
    return same?Plan.DIED+" at "+step:Plan.FROZE+" at "+step+", or the battery went out";
 }
 /** The text of a PAUSE record. */
 static String quiet(long ms){return "quiet="+ms;}
 private static long quiet(String s){
    try{return Long.parseLong(s.substring(s.indexOf('=')+1).trim());}catch(RuntimeException e){return HANG;}
 }
}