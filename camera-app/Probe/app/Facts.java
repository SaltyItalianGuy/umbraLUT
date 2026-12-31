// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.lang.reflect.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;

/** How the facts read the system's lists, Sony's libraries and the photos on the card. Only reads, and only files that are named here
    or by a test. No Android classes, tested on the PC. */
final class Facts {
 private Facts(){}
 /** Called in long loops: a sign of life, and the way out when the owner stops. */
 interface Beat{void beat()throws Stopped;}

 // What may be written down.
 private static final String[] SECRET={"serial","mac","ssid","gps","imei","user"};
 /** Something with such a name may tell whose camera it is. It stays out of every log. */
 static boolean secret(String name){
    String n=name.toLowerCase(Locale.US);for(String s:SECRET)if(n.contains(s))return true;return false;
 }
 /** One line of a system file for the log, or null when it is empty or has to stay out. Its name stands before the colon. */
 static String line(String s){
    // First who built the system, on which computer.
    s=s.replaceAll("[^ (]*@[^ )]*","*").replaceAll("[\\x00-\\x20]+"," ").trim();
    int i=s.indexOf(':');if(i>0&&secret(s.substring(0,i)))return null;
    return s.length()==0?null:s.length()>300?s.substring(0,300):s;
 }
 /** At most so many lines, without those that have to stay out. Null when the file cannot be read. */
 static List<String> lines(String path,int most){
    try{
       BufferedReader in=new BufferedReader(new FileReader(path),4096);
       try{ArrayList<String> l=new ArrayList<String>();String s;while(l.size()<most&&(s=in.readLine())!=null)if((s=line(s))!=null)l.add(s);return l;}finally{in.close();}
    }catch(IOException e){return null;}
 }
 /** What stands behind the colon of a line with this name, or null. */
 static String value(List<String> lines,String name){
    if(lines!=null)for(String s:lines){int i=s.indexOf(':');if(i>0&&s.substring(0,i).trim().equals(name))return s.substring(i+1).trim();}
    return null;
 }
 static String yes(boolean b){return b?"yes":"no";}

 // The memory and the folders of the system.
 /** /proc/self/maps: size, number of pieces and name of everything in it, the largest first. The first line is the sum. */
 static List<String> maps(BufferedReader in)throws IOException{
    final TreeMap<String,long[]> all=new TreeMap<String,long[]>();long sum=0,end=0,gap=0;String s;
    while((s=in.readLine())!=null){
       String[] a=s.trim().split(" +",6);int i=a[0].indexOf('-');if(i<0)continue;
       long from=Long.parseLong(a[0].substring(0,i),16),to=Long.parseLong(a[0].substring(i+1),16);
       if(end>0)gap=Math.max(gap,from-end);end=to;sum+=to-from;
       String n=a.length<6?"[no name]":a[5];long[] x=all.get(n);if(x==null)all.put(n,x=new long[2]);x[0]+=to-from;x[1]++;
    }
    ArrayList<String> names=new ArrayList<String>(all.keySet());
    Collections.sort(names,new Comparator<String>(){public int compare(String a,String b){long x=all.get(a)[0],y=all.get(b)[0];return x>y?-1:x<y?1:a.compareTo(b);}});
    ArrayList<String> l=new ArrayList<String>();l.add("all kB="+sum/1024+" largest gap kB="+gap/1024);
    for(String n:names)l.add("kB="+all.get(n)[0]/1024+" pieces="+all.get(n)[1]+" "+n);
    return l;
 }
 /** The line of /proc/mounts that a path belongs to, split into device, place, kind and options, or null. */
 static String[] mount(List<String> lines,String path){
    String[] r=null;
    if(lines!=null)for(String s:lines){
       String[] a=s.split(" ");if(a.length<4)continue;
       String at=a[1].equals("/")?"":a[1];
       if((path.equals(a[1])||path.startsWith(at+"/"))&&(r==null||a[1].length()>=r[1].length()))r=a;
    }
    return r;
 }

 // Sony's files.
 private static final byte[] START={0,0,0,0,-1,-1,0,0,-1,-1,-1,-1};
 /** Whether a file looks like a table that divides the image chip's memory. Whether it fits the sensor cannot be seen. */
 static boolean table(File f)throws IOException{
    long n=f.length();if(n<20||n>65536||n%4!=0)return false;
    byte[] b=new byte[12];DataInputStream in=new DataInputStream(new FileInputStream(f));
    try{in.readFully(b);}finally{in.close();}return Arrays.equals(b,START);
 }
 private static final Pattern TABLE=Pattern.compile("lib.+?[0-9]{1,2}m_(.+)_[0-9]{2}_[0-9]{2}\\.so");
 /** The app that a table was made for, PictureEffectPlus, or null. */
 static String family(String name){Matcher m=TABLE.matcher(name);return m.matches()?m.group(1):null;}
 static String sha(File f,Beat beat)throws Exception{
    MessageDigest d=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];FileInputStream in=new FileInputStream(f);
    try{int n;while((n=in.read(b))>0){d.update(b,0,n);beat.beat();}}finally{in.close();}
    StringBuilder s=new StringBuilder();for(byte x:d.digest())s.append(String.format(Locale.US,"%02x",x));return s.toString();
 }
 /** What a program calls to reach the memory of a photo. All cameras have the first four, newer ones the fifth as well. */
 static final String[] MEMORY={"_ZN6scalar18DeviceMemoryDiadem11getPropertyEPKc","_ZN6scalar13CameraSeqUtil11getInstanceEv",
   "_ZN6scalar13CameraSeqUtil15mapSharedMemoryEjjPPvS2_PjPi","_ZN6scalar13CameraSeqUtil17unmapSharedMemoryEPvji",
   "_ZN6scalar18DeviceMemoryDiadem21getPhysicalMemoryInfoERjS1_"};
 /** Which of these names stand in a library, each with a zero behind it. The library is read as a file and never loaded. All names begin with _ */
 static boolean[] find(File f,String[] names,Beat beat)throws Exception{
    boolean[] r=new boolean[names.length];byte[][] w=new byte[names.length][];int most=0;
    for(int i=0;i<w.length;i++){w[i]=(names[i]+"\0").getBytes("US-ASCII");most=Math.max(most,w[i].length);}
    byte[] b=new byte[65536];int has=0,n;FileInputStream in=new FileInputStream(f);
    try{
       while((n=in.read(b,has,b.length-has))>0){
          has+=n;beat.beat();
          for(int at=0;at<has;at++)if(b[at]=='_')for(int i=0;i<w.length;i++)if(!r[i]&&at+w[i].length<=has){int j=0;while(j<w[i].length&&b[at+j]==w[i][j])j++;r[i]=j==w[i].length;}
          // A name may go on in the next piece.
          int keep=Math.min(has,most-1);System.arraycopy(b,has-keep,b,0,keep);has=keep;
       }
    }finally{in.close();}
    return r;
 }

 // Classes. Only their lists are read: nothing of the class runs, and no value of a field is asked for.
 private static String type(Class<?> c){if(c.isArray())return type(c.getComponentType())+"[]";String n=c.getName();return n.substring(n.lastIndexOf('.')+1);}
 private static String mode(int m){return (Modifier.isPublic(m)?"":"-")+(Modifier.isStatic(m)?"static ":"");}
 private static String args(Class<?>[] a){StringBuilder s=new StringBuilder("(");for(Class<?> c:a)s.append(s.length()>1?",":"").append(type(c));return s.append(")").toString();}
 private static String join(List<String> l){Collections.sort(l);StringBuilder s=new StringBuilder();for(String x:l)s.append(s.length()>0?"; ":"").append(x);return s.toString();}
 /** name(arguments)result, a minus before what is not public. */
 static String methods(Class<?> c){
    ArrayList<String> l=new ArrayList<String>();
    for(Constructor<?> x:c.getDeclaredConstructors())l.add(mode(x.getModifiers())+"new"+args(x.getParameterTypes()));
    for(Method x:c.getDeclaredMethods())l.add(mode(x.getModifiers())+x.getName()+args(x.getParameterTypes())+type(x.getReturnType()));
    return join(l);
 }
 static String fields(Class<?> c){
    ArrayList<String> l=new ArrayList<String>();for(Field x:c.getDeclaredFields())l.add(mode(x.getModifiers())+x.getName()+" "+type(x.getType()));return join(l);
 }

 // Photos on the card.
 /** The folder that the camera puts photos in, or null. */
 static File newest(File root){
    File dcim=new File(root,"DCIM"),r=null;String[] l=dcim.list();
    if(l!=null)for(String n:l)if(Photos.folder(n)&&(r==null||n.compareTo(r.getName())>0)){File f=new File(dcim,n);if(f.isDirectory())r=f;}
    return r;
 }
 /** The last files with this ending in the order of their names, at most so many. */
 static List<File> last(File dir,String end,int most){
    ArrayList<String> n=new ArrayList<String>();String[] l=dir.list();
    if(l!=null)for(String s:l)if(s.charAt(0)!='.'&&s.toUpperCase(Locale.US).endsWith(end))n.add(s);
    Collections.sort(n);ArrayList<File> r=new ArrayList<File>();for(String s:n.subList(Math.max(0,n.size()-most),n.size()))r.add(new File(dir,s));return r;
 }
 /** All that is written down of a photo's name. */
 static String number(File photo){return photo.getName().replaceAll("[^0-9]","");}
 private static int le2(byte[] b,int p){return b[p]&255|(b[p+1]&255)<<8;}
 private static int le(byte[] b,int p){return le2(b,p)|le2(b,p+2)<<16;}
 /** Where an entry of a tag list stands. Out of bounds when there is none. */
 private static int entry(byte[] b,int dir,int tag){
    int n=le2(b,dir);if(n<=300)for(int p=dir+2;n>0;n--,p+=12)if(le2(b,p)==tag)return p;
    throw new IndexOutOfBoundsException();
 }
 private static final int[] PLAIN=new int[256];
 static{for(int i=0;i<256;i++)PLAIN[i]=i;for(int i=0;i<249;i++)PLAIN[i*i*i%249]=i;}
 /** Reads the front of a JPEG into b and says how often Sony enciphered its notes: 1 to 7, 0 for never or 8 times, which look the same,
     -1 when it has no such notes. Header.java needs the same number. */
 static int layers(File jpeg,byte[] b)throws IOException{
    FileInputStream in=new FileInputStream(jpeg);int has=0,n;
    try{while(has<b.length&&(n=in.read(b,has,b.length-has))>0)has+=n;}finally{in.close();}
    Arrays.fill(b,has,b.length,(byte)0);
    try{
       int o=2;while((b[o]&255)==0xff&&(b[o+1]&255)!=0xe1)o+=2+((b[o+2]&255)<<8|b[o+3]&255);
       if((b[o]&255)!=0xff||b[o+4]!='E'||b[o+5]!='x'||le2(b,o+10)!=0x4949)return -1;
       int t=o+10,exif=t+le(b,entry(b,t+le(b,t+4),0x8769)+8),own=t+le(b,entry(b,exif,0x927c)+8);
       if(b[own]=='S'&&b[own+1]=='O')own+=12;
       int w=entry(b,own,0x9408);if(le(b,w+4)<0x2bc)return -1;
       // The green part of the white balance is always 1024.
       int at=t+le(b,w+8)+0x2b8,x=b[at]&255,y=b[at+1]&255;
       for(int i=0;i<8;i++){if(x==0&&y==4)return i;x=PLAIN[x];y=PLAIN[y];}
    }catch(IndexOutOfBoundsException e){}
    return -1;
 }
 /** Bytes in a row, rows, and all bytes of the sensor's data in a RAW of the a7. */
 private static final int WIDE=6048,HIGH=4024,RAW=WIDE*HIGH;
 private static long tag(RandomAccessFile in,long dir,int tag)throws IOException{
    byte[] b=new byte[2];in.seek(dir);in.readFully(b);int n=le2(b,0);if(n>300)throw new IOException("Unexpected RAW notes");
    b=new byte[12*n];in.readFully(b);
    for(int p=0;p<b.length;p+=12)if(le2(b,p)==tag)return le2(b,p+2)==3?le2(b,p+8):le(b,p+8)&0xffffffffL;
    throw new IOException("A RAW without the note "+Integer.toHexString(tag));
 }
 /** Counts the blocks in the sensor's data that name the same place for their largest and their smallest value: all blocks, those, and
     those of them in which the two values differ. */
 static long[] places(File arw,Beat beat)throws Exception{
    RandomAccessFile in=new RandomAccessFile(arw,"r");
    try{
       byte[] b=new byte[8];in.readFully(b);if(le(b,0)!=0x2a4949)throw new IOException("Not a RAW");
       long d=tag(in,tag(in,le(b,4),0x14a),0x111),dir=tag(in,le(b,4),0x14a);
       if(tag(in,dir,0x103)!=32767||tag(in,dir,0x117)!=RAW)throw new IOException("Not a compressed RAW of the a7");
       long[] r=new long[3];b=new byte[WIDE*32];in.seek(d);
       for(int left=RAW;left>0;){int n=Math.min(left,b.length);in.readFully(b,0,n);blocks(b,n,r);left-=n;beat.beat();}
       return r;
    }finally{in.close();}
 }
 /** 16 bytes each: 11 bits for the largest value, 11 for the smallest, 4 for the place of each. */
 static void blocks(byte[] b,int n,long[] r){
    for(int i=0;i<n;i+=16){
       int x=b[i+3];r[0]++;
       if(((b[i+2]>>6&3)|(x&3)<<2)!=(x>>2&15))continue;
       r[1]++;int w=le(b,i);if((w&2047)!=(w>>11&2047))r[2]++;
    }
 }

 // Times and buttons.
 /** From nanoseconds. */
 static String times(long[] ns){
    long[] a=ns.clone();Arrays.sort(a);return String.format(Locale.US,"median ms=%.2f worst ms=%.2f",a[a.length/2]/1e6,a[a.length-1]/1e6);
 }
 private static final int[] KNOWN={103,105,106,108,207,232,514,516,517,518,520,521,522,523,524,525,526,527,528,529,530,532,533,572,595,597,598,599,600,601,
   610,611,620,622,623,624,628,629,630,631,633,634,635,638,645,646,647,648,649,659,680,772,774};
 /** Whether the scan code of a button is one that umbraLUT's notes explain. */
 static boolean known(int scan){return scan>=534&&scan<=551||Arrays.binarySearch(KNOWN,scan)>=0;}
}
