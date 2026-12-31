// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;

/** Tests of what the facts read and what they leave out, on the PC. The argument is an empty folder. Run from the folder Probe. */
public final class FactsTest {
 private static File base;private static int beats;
 private static final Facts.Beat BEAT=new Facts.Beat(){public void beat(){beats++;}};
 private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 private static File file(String name,byte[]... parts)throws IOException{
    File f=new File(base,name);FileOutputStream o=new FileOutputStream(f);try{for(byte[] b:parts)o.write(b);}finally{o.close();}return f;
 }
 public static void main(String[] a)throws Exception{
    base=new File(a[0]);
    secrets();system();tables();library();classes();folders();layers();blocks();buttons();lists();
    System.out.println("Umbra Probe: the facts are read right");
 }
 /** The names and numbers here are made up. */
 private static void secrets()throws Exception{
    for(String s:new String[]{"Serial\t\t: 0000000012ab34cd","serial number : 7","Mac address: 00:11:22:33:44:55","SSID: home","gps-latitude: 1","IMEI: 1","User name: x"})check(Facts.line(s)==null,"has to stay out: "+s);
    for(String s:new String[]{"PROP_MODEL_SERIAL_CODE","ro.serialno","wlan.mac","GPS","persist.user"})check(Facts.secret(s),s);
    check(!Facts.secret("device.memory")&&!Facts.secret("input.mode.sw.mode.list"),"harmless names");
    check(Facts.line("Features\t: swp half vfp").equals("Features : swp half vfp")&&Facts.line(" \t ")==null,"one line");
    String v=Facts.line("Linux version 2.6.35 (somebody@some-machine) (gcc version 4.4.1 (x) ) #1 PREEMPT Tue Jan 1 10:00:00 JST 2013");
    check(v.startsWith("Linux version 2.6.35 (*) (gcc version 4.4.1")&&v.indexOf("somebody")<0&&v.indexOf("machine")<0&&v.endsWith("10:00:00 JST 2013"),"who built it: "+v);
    File f=file("CPUINFO.TXT","Processor\t: ARMv7\nSerial\t\t: 0000000012ab34cd\n\nFeatures\t: vfpv3\nMore: 1\nLast: 1\n".getBytes("US-ASCII"));
    List<String> l=Facts.lines(f.getPath(),3);
    check(l.size()==3&&l.toString().indexOf("12ab34cd")<0&&Facts.value(l,"Features").equals("vfpv3")&&Facts.value(l,"Serial")==null,"the serial number stays out of a file");
    check(Facts.lines(new File(base,"NONE").getPath(),3)==null&&Facts.value(null,"x")==null,"no such file");
    check(Facts.number(new File("DSC01234.JPG")).equals("01234")&&Facts.number(new File("_DSC0007.ARW")).equals("0007"),"only the number of a photo");
 }
 private static void system()throws Exception{
    List<String> l=Facts.maps(new BufferedReader(new StringReader("00008000-0000a000 r-xp 00000000 1f:01 12   /system/bin/app\n0000a000-0000b000 rw-p 00000000 00:00 0 \n0010b000-0020b000 r--p 00000000 1f:01 13   /system/lib/a b.so\n0020b000-0020c000 rw-p 00100000 1f:01 13   /system/lib/a b.so\n")));
    check(l.size()==4&&l.get(0).equals("all kB=1040 largest gap kB=1024")&&l.get(1).equals("kB=1028 pieces=2 /system/lib/a b.so")&&l.get(3).equals("kB=4 pieces=1 [no name]"),"maps "+l);
    List<String> m=Arrays.asList("rootfs / rootfs ro 0 0","/dev/a /data yaffs2 rw,nosuid 0 0","tmpfs /data/data tmpfs rw 0 0","/dev/vold/179:1 /mnt/sdcard vfat rw 0 0","broken");
    check(Facts.mount(m,"/data/data")[2].equals("tmpfs")&&Facts.mount(m,"/data")[0].equals("/dev/a")&&Facts.mount(m,"/data/database")[0].equals("/dev/a")
      &&Facts.mount(m,"/system")[0].equals("rootfs")&&Facts.mount(m,"/mnt/sdcard")[2].equals("vfat")&&Facts.mount(null,"/data")==null,"mounts");
 }
 private static void tables()throws Exception{
    byte[] b=new byte[1840];for(int i:new int[]{4,5,8,9,10,11})b[i]=-1;
    check(Facts.table(file("T1.BIN",b)),"a table");
    check(!Facts.table(file("T2.BIN",Arrays.copyOf(b,19)))&&!Facts.table(file("T3.BIN",Arrays.copyOf(b,21)))&&!Facts.table(file("T4.BIN",Arrays.copyOf(b,65540))),"sizes");
    b[6]=1;check(!Facts.table(file("T5.BIN",b)),"another start");
    check("PictureEffectPlus".equals(Facts.family("libILDCSC_MUSASHI8Gb24m_PictureEffectPlus_00_02.so"))&&"LightShaft".equals(Facts.family("libunknown16m_LightShaft_00_00.so"))&&Facts.family("libc.so")==null,"families");
 }
 private static void library()throws Exception{
    // The first name lies across the border of two pieces, the second at the very end, the third has no zero behind it.
    byte[] b=new byte[200000];Arrays.fill(b,(byte)'_');
    byte[] x=(Facts.MEMORY[0]+"\0").getBytes("US-ASCII"),y=(Facts.MEMORY[1]+"\0").getBytes("US-ASCII"),z=(Facts.MEMORY[2]+"x").getBytes("US-ASCII");
    System.arraycopy(x,0,b,65536-10,x.length);System.arraycopy(z,0,b,100,z.length);System.arraycopy(y,0,b,b.length-y.length,y.length);
    beats=0;
    check(Arrays.toString(Facts.find(file("LIB.SO",b),Facts.MEMORY,BEAT)).equals("[true, true, false, false, false]")&&beats>=3,"names in a library");
    for(int at=65536-60;at<65536+3;at++){Arrays.fill(b,(byte)'_');System.arraycopy(x,0,b,at,x.length);check(Facts.find(file("LIB.SO",b),Facts.MEMORY,BEAT)[0],"border "+at);}
    check(Facts.sha(file("ABC.TXT","abc".getBytes("US-ASCII")),BEAT).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),"SHA-256");
 }
 static boolean started;
 static final class Sleeping {
    static{started=true;}
    static int number=5;private String[] names;
    Sleeping(int a){}
    static void go(byte[] b,String s){}
    private int[] stay(){return null;}
 }
 private static void classes()throws Exception{
    Class<?> c=Class.forName("cam.umbra.intercept.FactsTest$Sleeping",false,FactsTest.class.getClassLoader());
    String m=Facts.methods(c),f=Facts.fields(c);
    check(m.equals("-new(int); -static go(byte[],String)void; -stay()int[]")&&f.equals("-names String[]; -static number int"),"lists "+m+" / "+f);
    check(!started,"a class runs when it is only looked at");
 }
 private static void folders()throws Exception{
    File root=new File(base,"CARD");check(Facts.newest(root)==null,"no DCIM");
    for(String s:new String[]{"DCIM/100MSDCF","DCIM/101MSDCF","DCIM/THUMBS","DCIM/999"})check(new File(root,s).mkdirs(),s);
    check(new File(root,"DCIM/102MSDCF").createNewFile(),"a file with the name of a folder");
    File d=Facts.newest(root);check(d.getName().equals("101MSDCF"),"newest folder");
    for(String s:new String[]{"DSC00003.JPG","DSC00001.JPG","DSC00002.jpg","DSC00002.ARW",".DSC0009.JPG"})check(new File(d,s).createNewFile(),s);
    List<File> l=Facts.last(d,".JPG",2);check(l.size()==2&&l.get(0).getName().equals("DSC00002.jpg")&&l.get(1).getName().equals("DSC00003.JPG")&&Facts.last(d,".ARW",2).size()==1,"last files");
 }
 private static byte[] front()throws IOException{
    File f=new File("../UmbraApp/raw/FRONT.BIN");byte[] b=new byte[(int)f.length()];
    DataInputStream in=new DataInputStream(new FileInputStream(f));try{in.readFully(b);}finally{in.close();}return b;
 }
 private static int le(byte[] b,int p,int n){int v=0;for(int i=0;i<n;i++)v|=(b[p+i]&255)<<8*i;return v;}
 private static int find(byte[] b,int dir,int tag){for(int p=dir+2,n=le(b,dir,2);n>0;n--,p+=12)if(le(b,p,2)==tag)return p;throw new AssertionError("tag "+tag);}
 /** The notes of the RAW that umbraLUT brings, put into a JPEG and enciphered as Sony does it. */
 private static void layers()throws Exception{
    byte[] b=front(),room=new byte[131072],start={-1,(byte)0xd8,-1,(byte)0xe1,-1,-1,'E','x','i','f',0,0};
    int maker=find(b,le(b,find(b,le(b,4,4),0x8769)+8,4),0x927c),own=le(b,maker+8,4),at=le(b,find(b,own,0x9408)+8,4);
    // A JPEG has Sony's name before this list, so it moves to the end.
    byte[] notes=Arrays.copyOf(b,40000+12+2+12*le(b,own,2));System.arraycopy("SONY DSC ".getBytes("US-ASCII"),0,notes,40000,9);
    System.arraycopy(b,own,notes,40012,notes.length-40012);notes[maker+8]=(byte)40000;notes[maker+9]=(byte)(40000>>8);
    notes[at+0x2b8]=0;notes[at+0x2b9]=4;
    for(int k=0;k<=17;k++){
       check(Facts.layers(file("NOTES.JPG",start,notes),room)==k%8,"enciphered "+k+" times");
       for(int i=at+0x2b8;i<at+0x2ba;i++){int v=notes[i]&255;if(v<249)notes[i]=(byte)(v*v*v%249);}
    }
    notes[at+0x2b8]=1;check(Facts.layers(file("NOTES.JPG",start,notes),room)==-1,"no white balance in the notes");
    check(Facts.layers(file("NONE.JPG",new byte[]{-1,(byte)0xd8,-1,(byte)0xdb,0,4,0,0}),room)==-1&&Facts.layers(file("EMPTY.JPG"),room)==-1,"no notes");
    Random r=new Random(1);byte[] any=new byte[70000];
    for(int i=0;i<300;i++){
       r.nextBytes(any);if(i%2==0)System.arraycopy(start,0,any,0,start.length);
       if(i%4==0){any[12]=any[13]='I';any[14]=42;any[15]=0;any[18]=any[19]=0;}
       int x=Facts.layers(file("ANY.JPG",any),room);check(x>=-1&&x<8,"damaged photo");
    }
 }
 private static byte[] block(int most,int least,int a,int b){int w=most|least<<11|a<<22|b<<26;return new byte[]{(byte)w,(byte)(w>>8),(byte)(w>>16),(byte)(w>>24),0,0,0,0,0,0,0,0,0,0,0,0};}
 private static void blocks()throws Exception{
    for(int a=0;a<16;a++)for(int c=0;c<16;c++)for(int[] v:new int[][]{{0,0},{2047,2047},{2047,0},{300,299}}){
       long[] r=new long[3];Facts.blocks(block(v[0],v[1],a,c),16,r);
       check(r[0]==1&&r[1]==(a==c?1:0)&&r[2]==(a==c&&v[0]!=v[1]?1:0),"block "+a+" "+c);
    }
    byte[] b=front();int data=6048*4024;
    File f=new File(base,"RAW.ARW");RandomAccessFile o=new RandomAccessFile(f,"rw");
    try{
       byte[] good=new byte[6048];for(int i=0;i<good.length;i+=16)System.arraycopy(block(500,100,3,9),0,good,i,16);
       o.write(b);for(int y=0;y<4024;y++)o.write(good);
       o.seek(b.length);o.write(block(80,80,0,0));o.seek(b.length+data-16);o.write(block(90,80,5,5));
    }finally{o.close();}
    check(Arrays.toString(Facts.places(f,BEAT)).equals("["+data/16+", 2, 1]"),"blocks of a RAW");
    check(f.delete(),"removed");
    for(byte[] x:new byte[][]{new byte[]{1,2,3},b,Arrays.copyOf(b,5000),new byte[5000]}){boolean no=false;try{Facts.places(file("BAD.ARW",x),BEAT);}catch(IOException e){no=true;}check(no,"no RAW, or one that is cut off");}
 }
 private static void buttons(){
    for(int c:new int[]{103,207,514,534,551,595,680,774})check(Facts.known(c),"known "+c);
    for(int c:new int[]{0,-82,102,552,700})check(!Facts.known(c),"new "+c);
    check(Facts.times(new long[]{3000000,1000000,2000000}).equals("median ms=2.00 worst ms=3.00"),"times");
    FactsButtons.Heard h=new FactsButtons.Heard();
    h.add(514,82,true,0,5);h.add(514,82,false,0,1);h.add(518,27,true,0,3);h.add(518,27,true,1,3);h.add(518,27,false,0,3);
    h.add(514,82,true,0,1);h.add(514,82,false,0,1);check(!h.over(),"MENU once at the start and once at the end");
    h.add(514,82,true,0,1);h.add(514,82,true,1,1);check(!h.over(),"still held");h.add(514,82,false,0,1);check(h.over(),"MENU twice");
    h.add(0,24,true,0,1);
    check(h.sums.size()==3&&h.sums.get(518).downs==1&&h.sums.get(518).repeats==1&&h.sums.get(518).ups==1&&h.sums.get(514).late==5&&h.sums.containsKey(-24),"sums");
    check(h.next().equals("scan=514 key=82 down repeat=0 late ms=5"),"lines");
 }
 private static void lists(){
    StringBuilder all=new StringBuilder(),other=new StringBuilder();
    for(Test t:TestsFacts.ALL){all.append(t.id).append(' ');check(t.stage.equals(Test.FACTS)&&t.photos==0&&(t.risk=='R'||t.risk=='W')&&t.needs.length==0&&t.batch(),"class of "+t.id);}
    for(Test t:Plan.tests(false))other.append(t.id).append(' ');
    check(all.toString().equals("F1 F2 F3 F4 F5 F6 F7 F8 F9 F10 F11 F12 F13 F14 F15 F16 F18 F19 F17 "),"all facts: "+all);
    check(other.toString().equals(all.toString().replace("F16 ","")),"only F16 needs the a7: "+other);
 }
}
