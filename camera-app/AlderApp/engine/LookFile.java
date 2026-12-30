// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.zip.CRC32;

/** A look on the card, in the folder ALDER, written by Umbra Studio. All numbers are little endian. The full description is in
    docs/LOOK-FILE.md.
    NAME.ALT  "ALT2": a table for JPEGs with 64 x 64 x 128 steps, and where the steps lie.
    NAME.ALR  "ALR1": finished tables for RAW files, one for each white balance. It names its .ALT by the check value.
    NAME.ALD  the look for the live view, see Profile. It may be missing. */
final class LookFile {
 static final int HEAD=5120,TABLE=2097152,CUBE=215622,SIZE=HEAD+TABLE+CUBE,PLACES=64;
 /** A finished RAW table for one white balance: Sony's name, kelvin or 0, and the gains it was made for (of 1024). */
 static final class White{
    final String mode;final int kelvin,red,blue,index;private final int crc;
    White(String m,int k,int r,int b,int i,int c){mode=m;kelvin=k;red=r;blue=b;index=i;crc=c;}
    boolean is(String m,int k){return mode.equals(m)&&(kelvin==0||kelvin==k);}
    /** For the settings. */
    String key(){return mode+","+kelvin;}
    public String toString(){return mode+(kelvin>0?" "+kelvin:"");}
 }
 private final File file;final String fileName,name,credit;final int crc;
 /** The fixed white balance in kelvin, or 0. */
 final int white;
 /** Where the steps of U, V and Y lie. */
 private final byte[] places=new byte[256];
 /** The finished RAW tables, empty when RAW-LUT does not work with this look. noRaw says why. */
 List<White> whites=Collections.emptyList();String noRaw="NO RAW TABLES, SEND IT AGAIN WITH UMBRA STUDIO";
 private final short[] rawPlaces=new short[256];
 private LookFile(File f,String n,String by,int c,int w){file=f;fileName=f.getName();name=n;credit=by;crc=c;white=w;}
 static int white(int v){int k=v>>>16;return (v&0xffff)==0x4257&&k>=2500&&k<=9900&&k%100==0?k:0;}
 private static void check(boolean ok,String s)throws IOException{if(!ok)throw new IOException(s);}
 private static String text(byte[] h,int at,int max)throws IOException{int n=0;while(n<max&&h[at+n]!=0)n++;return new String(h,at,n,"UTF-8");}
 private static ByteBuffer little(byte[] b){return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);}
 /** Reads only the headers, so a list of looks is quick. The tables are checked when they are loaded. */
 static LookFile open(File f)throws IOException{
    byte[] h=new byte[HEAD];ByteBuffer b=little(h);
    DataInputStream in=new DataInputStream(new FileInputStream(f));
    try{
       in.readFully(h,0,4);
       check(b.getInt(0)!=0x31544c41,"Made for an older umbraLUT. Send it again with Umbra Studio");
       check(b.getInt(0)==0x32544c41,"Not a look");in.readFully(h,4,HEAD-4);
    }catch(EOFException e){throw new IOException("Incomplete file");}finally{in.close();}
    check(b.getShort(4)==HEAD&&h[7]==4&&b.getInt(8)==SIZE-HEAD&&h[52]==64&&h[53]==64&&(h[54]&255)==128,"Newer than this umbraLUT");
    check(f.length()==SIZE,f.length()<SIZE?"Incomplete file":"Wrong size");
    String n=text(h,16,32);check(n.length()>0&&h[47]==0,"Bad name");
    LookFile l=new LookFile(f,n,text(h,4608,256),b.getInt(12),white(b.getInt(48)));
    System.arraycopy(h,PLACES,l.places,0,256);
    l.raw();return l;
 }
 private File beside(String end){String n=file.getName();return new File(file.getParentFile(),n.substring(0,n.lastIndexOf('.'))+end);}
 /** The list of finished RAW tables. Without it the look still works for JPEGs. */
 private void raw(){
    File f=beside(".ALR");byte[] h=new byte[4096];if(!f.exists())return;
    try{
       DataInputStream in=new DataInputStream(new FileInputStream(f));try{in.readFully(h);}finally{in.close();}
       ByteBuffer b=little(h);int n=h[6]&255;CRC32 c=new CRC32();c.update(h,12,4084);
       if(b.getInt(0)!=0x31524c41||b.getShort(4)!=4096||h[16]!=64||(h[17]&255)!=128||h[18]!=64||n<1||n>64){noRaw="RAW TABLES NEWER THAN THIS umbraLUT";return;}
       if((int)c.getValue()!=b.getInt(8)||f.length()!=4096+(long)n*TABLE){noRaw="RAW TABLES INCOMPLETE, SEND THE LOOK AGAIN";return;}
       if(b.getInt(12)!=crc){noRaw="RAW TABLES OF AN OLDER VERSION, SEND THE LOOK AGAIN";return;}
       for(int i=0;i<256;i++)rawPlaces[i]=b.getShort(64+2*i);
       ArrayList<White> l=new ArrayList<White>();
       for(int i=0;i<n;i++){int at=1024+32*i;l.add(new White(text(h,at,24),b.getShort(at+24)&0xffff,b.getShort(at+26)&0xffff,b.getShort(at+28)&0xffff,i,b.getInt(3072+4*i)));}
       whites=l;noRaw=null;
    }catch(IOException e){noRaw="RAW TABLES CANNOT BE READ";}
 }
 /** The finished table for this white balance, or null. */
 White table(String mode,int kelvin){for(White w:whites)if(w.is(mode,kelvin))return w;return null;}
 White find(String key){for(White w:whites)if(w.key().equals(key))return w;return null;}
 /** Reads the JPEG table into new native memory, outside the 24 MB heap, with the lists of its steps behind it. Nothing is kept when
     any byte is wrong. */
 long load()throws IOException{
    long p=PackedLut.reserve(Direct.size());check(p!=0,"Not enough memory");boolean ok=false;
    DataInputStream in=null;
    try{
       in=new DataInputStream(new FileInputStream(file));byte[] h=new byte[HEAD],part=new byte[65536];in.readFully(h);
       check(little(h).getInt(12)==crc,"The file changed");
       CRC32 c=new CRC32();c.update(h,16,HEAD-16);ByteBuffer out=PackedLut.wrap(p,TABLE);
       for(int i=0;i<TABLE;i+=part.length){in.readFully(part);c.update(part,0,part.length);out.put(part);}
       // The rest is for Studio only. It counts for the check value.
       for(int left=CUBE;left>0;){int n=Math.min(left,part.length);in.readFully(part,0,n);c.update(part,0,n);left-=n;}
       check(in.read()==-1&&(int)c.getValue()==crc,"Damaged file");
       int kind=Direct.lists(p,places);check(kind!=0,"Steps out of order");PackedLut.keep(p,kind);
       ok=true;return p;
    }catch(EOFException e){throw new IOException("Incomplete file");}
    finally{if(in!=null)in.close();if(!ok)PackedLut.give(p);}
 }
 /** Reads a finished RAW table into memory of RawLook.size() bytes. */
 void load(White w,long p)throws IOException{
    RandomAccessFile in=new RandomAccessFile(beside(".ALR"),"r");
    try{
       in.seek(4096+(long)w.index*TABLE);byte[] part=new byte[65536];CRC32 c=new CRC32();ByteBuffer out=PackedLut.wrap(p,TABLE);
       for(int i=0;i<TABLE;i+=part.length){in.readFully(part);c.update(part,0,part.length);out.put(part);}
       check((int)c.getValue()==w.crc,"Damaged RAW table");check(RawLook.lists(p,rawPlaces),"RAW steps out of order");
    }catch(EOFException e){throw new IOException("Incomplete RAW table");}
    finally{in.close();}
 }
 /** The look for the live view, or null when there is none. That is no mistake. */
 Profile live(Trace log){
    File f=beside(".ALD");if(!f.exists())return null;
    try{return Profile.read(f);}catch(Exception e){if(log!=null)log.line("LIVE look "+f.getName()+" "+Trace.why(e));return null;}
 }
 /** The a7 lists names such as "Gold 200.alt" but does not open them. */
 static boolean plain(String n){return n.matches("[A-Z0-9]{1,8}[.]ALT");}
 static String why(String n,Exception e){
    if(e instanceof FileNotFoundException&&!plain(n))return "The camera cannot open this name. Use 1 to 8 of A-Z and 0-9";
    String s=e.getMessage();return s==null?Trace.why(e):s;
 }
 /** Looks in the ALDER folder. bad gets the file name and the reason of each one that cannot be used. */
 static List<LookFile> list(File dir,Trace log,List<String[]> bad){
    ArrayList<LookFile> l=new ArrayList<LookFile>();
    String[] names=dir.list();
    if(names==null)return l;
    Arrays.sort(names);
    for(String n:names)if(!n.startsWith(".")&&n.toUpperCase(Locale.US).endsWith(".ALT"))
       try{l.add(open(new File(dir,n)));}catch(IOException e){String w=why(n,e);bad.add(new String[]{n,w});if(log!=null)log.line("LOOK not usable "+n+" "+w);}
    return l;
 }
}
