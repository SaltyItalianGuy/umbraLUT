// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
public class AppTest {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 private static byte[] smp(int look,int id,byte[] data,int w,int h){
    java.nio.ByteBuffer b=java.nio.ByteBuffer.allocate(32+data.length).order(java.nio.ByteOrder.LITTLE_ENDIAN);
    java.util.zip.CRC32 c=new java.util.zip.CRC32();c.update(data);
    b.put("SMP1".getBytes()).putShort((short)w).putShort((short)h).putInt(id).putInt(look).putInt((int)c.getValue()).putInt(data.length).putLong(0).put(data);
    return b.array();
 }
 private static String no(File dir,int look,int id){
    try{if(look==0)SampleFile.before(dir,4,2);else SampleFile.after(dir,4,2,look,id);return "";}catch(IOException e){return e.getMessage();}
 }
 /** A list cut short by full memory is made anew the next time, not taken for the finished one. */
 static void photos(File root)throws Exception{
    File dir=new File(root,"PHOTOS/DCIM/101TESTS");dir.mkdirs();for(int i=1;i<4;i++)new File(dir,"_DSC000"+i+".JPG").createNewFile();
    final Photos p=new Photos(new File(root,"PHOTOS"));check(p.refresh()&&p.all().size()==3&&!p.refresh(),"photos "+p.all());
    new File(dir,"_DSC0004.JPG").createNewFile();
    java.lang.reflect.Field f=Photos.class.getDeclaredField("names");f.setAccessible(true);
    @SuppressWarnings("unchecked") java.util.Map<String,String[]> names=(java.util.Map<String,String[]>)f.get(p);
    f.set(p,new java.util.HashMap<String,String[]>(names){int n;public String[] get(Object k){if(++n==2)throw new OutOfMemoryError();return super.get(k);}});
    boolean full=false;try{p.refresh();}catch(OutOfMemoryError e){full=true;}check(full&&p.all().size()==3,"list cut short");
    check(p.refresh()&&p.all().size()==4&&p.all().get(0).equals("101TESTS/_DSC0004.JPG")&&!p.refresh(),"list after full memory "+p.all());
 }
 /** Pictures of Umbra Studio: only whole ones, for this look and this picture. */
 static void samples(File root)throws Exception{
    File dir=new File(root,"SAMPLE");dir.mkdir();
    byte[] two=new byte[32],one=new byte[16];for(int i=0;i<32;i++)two[i]=(byte)(i*7);
    java.util.zip.CRC32 c=new java.util.zip.CRC32();c.update(two,16,16);int id=(int)c.getValue(),look=0xA1B2;
    File before=new File(dir,"BEFORE.SMP"),after=new File(dir,"0000A1B2.SMP");
    byte[] good=smp(0,id,two,4,2);
    check(no(dir,0,0).length()>0,"no file");
    Files.write(before.toPath(),good);Files.write(after.toPath(),smp(look,id,one,4,2));
    SampleFile s=SampleFile.before(dir,4,2);
    check(s.id==id&&s.pixels[1]==7&&s.yuv[0]==(byte)112,"sample read");
    check(no(dir,look,id).equals(""),"after read "+no(dir,look,id));
    check(no(dir,look,id+1).equals("For another picture"),"another picture");
    Files.write(after.toPath(),smp(look+1,id,one,4,2));check(no(dir,look,id).equals("For another look"),"another look");
    Files.write(after.toPath(),smp(look,id,one,2,4));check(no(dir,look,id).equals("Another picture size"),"turned");
    Files.write(before.toPath(),Arrays.copyOf(good,50));check(no(dir,0,0).startsWith("Wrong size"),"cut off");
    Files.write(before.toPath(),smp(0,id+1,two,4,2));check(no(dir,0,0).equals("For another picture"),"own id");
    for(int i=0;i<good.length;i++){byte[] x=good.clone();x[i]^=16;Files.write(before.toPath(),x);check(no(dir,0,0).length()>0,"flipped byte "+i);}
 }
 private static String no(File f){try{LookFile.open(f);return "";}catch(IOException e){return ""+e.getMessage();}}
 /** Umbra Studio's own sample files, and damaged copies of them. */
 static void looks(File root)throws Exception{
    File from=new File("host/looks");if(!from.exists()){System.out.println("NO sample looks, not tested");return;}
    File dir=new File(root,"ALDER");dir.mkdir();
    for(String n:new String[]{"GOLD200","GOLD55"})for(String e:new String[]{".ALT",".ALR",".ALD"})Files.copy(new File(from,n+e).toPath(),new File(dir,n+e).toPath());
    byte[] good=Files.readAllBytes(new File(dir,"GOLD200.ALT").toPath());
    Files.write(new File(dir,"SHORT.ALT").toPath(),Arrays.copyOf(good,1000000));byte[] old=good.clone();old[3]='1';Files.write(new File(dir,"OLD.ALT").toPath(),old);
    byte[] more=good.clone();more[54]=64;Files.write(new File(dir,"OTHER.ALT").toPath(),more);
    // A look without RAW tables, and one whose tables belong to another version of it.
    Files.write(new File(dir,"PLAIN.ALT").toPath(),good);byte[] later=good.clone();later[12]^=1;Files.write(new File(dir,"LATER.ALT").toPath(),later);Files.copy(new File(from,"GOLD200.ALR").toPath(),new File(dir,"LATER.ALR").toPath());
    java.util.List<String[]> bad=new java.util.ArrayList<String[]>();java.util.Map<String,LookFile> m=new java.util.HashMap<String,LookFile>();
    for(LookFile l:LookFile.list(dir,null,bad))m.put(l.fileName,l);
    StringBuilder b=new StringBuilder();for(String[] x:bad)b.append(x[0]).append(": ").append(x[1]).append(" / ");System.out.println("looks not usable "+b);
    check(m.size()==4&&bad.size()==3&&b.indexOf("OLD.ALT: Made for an older")>=0&&b.indexOf("SHORT.ALT: Incomplete")>=0,"list of looks "+m.keySet());
    LookFile g=m.get("GOLD200.ALT"),h=m.get("GOLD55.ALT");System.out.println("looks "+g.name+" "+g.whites+", "+h.name+" "+h.white+" K "+h.whites);
    check(g.white==0&&g.noRaw==null&&g.whites.size()==9&&g.table("auto",0)==null&&g.table("daylight",5500)==g.find("daylight,0")&&g.find("")==null,"RAW tables of a look");
    check(h.white==5500&&h.whites.size()==1&&h.find("color-temp,5500")==h.table("color-temp",5500)&&h.table("color-temp",4300)==null,"RAW table of a look with its own white balance");
    check(m.get("PLAIN.ALT").noRaw.contains("NO RAW TABLES")&&m.get("LATER.ALT").noRaw.contains("OLDER VERSION"),"RAW tables that do not fit");
    check(g.live(null)!=null&&m.get("PLAIN.ALT").live(null)==null,"look for the live view");
 }
 private static int le2(byte[] b,int p){return b[p]&255|(b[p+1]&255)<<8;}
 private static int le(byte[] b,int p){return le2(b,p)|le2(b,p+2)<<16;}
 private static void put(byte[] b,int p,int v,int n){for(int i=0;i<n;i++)b[p+i]=(byte)(v>>>8*i);}
 private static byte[] cipher(byte[] s,int k){byte[] r=s.clone();for(;k>0;k--)for(int i=0;i<r.length;i++){int v=r[i]&255;if(v<249)r[i]=(byte)(v*v*v%249);}return r;}
 private static int tag(byte[] b,int d,int key){for(int i=0;i<le2(b,d);i++)if(le2(b,d+2+12*i)==key)return d+10+12*i;throw new AssertionError("no tag "+key);}
 private static int exif(byte[] b){return le(b,tag(b,le(b,4),0x8769));}
 private static int maker(byte[] b){int m=le(b,tag(b,exif(b),0x927c));return b[m]=='S'?m+12:m;}
 /** A JPEG of 624 x 416 as RAW-LUT saves it. The pattern's own tag lists stand in for Sony's. */
 private static byte[] small(byte[] front,byte[] notes,int layers,int preview){
    final int T=65000;byte[] x=Arrays.copyOf(front,T),o=new byte[12+T+32+preview];int e=exif(x),m=maker(x);
    put(x,tag(x,e,0xa002),624,4);put(x,tag(x,e,0xa003),416,4);int s=le(x,tag(x,m,0xb02b));put(x,s,416,4);put(x,s+4,624,4);
    System.arraycopy(cipher(notes,layers),0,x,le(x,tag(x,m,0x9408)),notes.length);
    // The pattern has no preview among Sony's notes, so another entry becomes one.
    int p=tag(x,m,0xa100);put(x,p-8,0x2001,2);put(x,p-4,preview+32,4);put(x,p,T,4);
    byte[] h={-1,-40,-1,-31,(byte)((T+8)>>8),(byte)(T+8),'E','x','i','f'};System.arraycopy(h,0,o,0,h.length);System.arraycopy(x,0,o,12,T);
    for(int i=0;i<preview;i++)o[12+T+32+i]=(byte)(i*31+7);o[12+T+32]=0;o[12+T+33]=(byte)0xd8;return o;
 }
 /** The front of a RAW for many saves in a row, and with a preview that fits and one that does not. */
 static void fronts(File root)throws Exception{
    byte[] f=Files.readAllBytes(Paths.get("raw/FRONT.BIN")),keep=f.clone();int w=tag(f,maker(f),0x9408),at=le(f,w),e=exif(f),s=le(f,tag(f,maker(f),0xb02b));
    byte[] notes=new byte[le(f,w-4)];new java.util.Random(3).nextBytes(notes);put(notes,0x2b6,2412,2);put(notes,0x2b8,1024,2);put(notes,0x2ba,1688,2);
    File j=new File(root,"SMALL.JPG");Header.Room room=new Header.Room();int end=f.length+24337152;
    for(int k=1;k<=17;k++){
       Files.write(j.toPath(),small(f,notes,k,200000));Header h;try{h=Header.build(f,j,end,room);}catch(IOException x){throw new AssertionError("save "+k+" "+x.getMessage());}
       check(Arrays.equals(h.balance,new int[]{2412,1024,1688})&&h.layers==(k-1)%8+1&&Arrays.equals(Arrays.copyOfRange(h.front,at,at+notes.length),cipher(notes,1)),"notes of save "+k);
       check(le(h.front,tag(f,e,0xa002))==6000&&le(h.front,tag(f,e,0xa003))==4000&&le(h.front,s)==4000&&le(h.front,s+4)==6000,"the RAW has the size of the small JPEG");
    }
    int from=tag(f,le(f,4),0x201),place=le(f,from),fits=f.length-place;
    for(int n:new int[]{fits,fits+1}){
       Files.write(j.toPath(),small(f,notes,1,n));Header h=Header.build(f,j,end,room);boolean in=n==fits;
       check(le(h.front,tag(f,le(f,4),0x202))==n&&le(h.front,from)==(in?place:end)&&h.more==(in?0:n)&&(in?h.front[place]:h.tail[0])==-1,"preview of "+n);
    }
    check(Arrays.equals(f,keep),"the pattern changed");
    Files.write(j.toPath(),small(f,new byte[notes.length],1,200000));boolean no=false;try{Header.build(f,j,end,room);}catch(IOException x){no=true;}check(no,"notes without a white balance accepted");
 }
 /** The photo folder is only listed again when its names have changed. */
 static void folder(File root)throws Exception{
    final long[] names={1};final int[] lists={0};byte[] jpg={-1,-40,-1,-64,0,8,8,0,16,0,16,1,-1,-38,0,2,5,5,-1,-39};File dir=new File(root,"DCIM/102TESTS");dir.mkdir();
    CardCheck c=new CardCheck(root){long names(File d){return names[0];}File scan(boolean first)throws IOException{lists[0]++;return super.scan(first);}};lists[0]=0;
    for(int i=0;i<10;i++)check(c.verify(16,16)==null,"nothing new");check(lists[0]==1,"listed times="+lists[0]);
    Files.write(new File(dir,"_DSC0004.JPG").toPath(),jpg);Files.write(new File(dir,"_DSC0005.JPG").toPath(),jpg);names[0]=2;
    check(c.verify(16,16)==null&&"102TESTS/_DSC0004.JPG".equals(c.verify(16,16))&&lists[0]==2,"new JPEG");
    c.advance("102TESTS/_DSC0004.JPG");check(c.verify(16,16)==null&&"102TESTS/_DSC0005.JPG".equals(c.verify(16,16))&&lists[0]==3,"the one behind it");
    c.advance("102TESTS/_DSC0005.JPG");check(c.verify(16,16)==null,"both confirmed");
    // The number stays, as when Sony begins a new folder.
    File next=new File(root,"DCIM/103TESTS");next.mkdir();Files.write(new File(next,"_DSC0001.JPG").toPath(),jpg);Thread.sleep(600);
    check(c.verify(16,16)==null&&"103TESTS/_DSC0001.JPG".equals(c.verify(16,16)),"new folder");
 }
 public static void main(String[] a)throws Exception{
    String on="/android/system/etc/memmap/libILDCSC_MUSASHI8Gb24m_PictureEffectPlus_00_02.so",dl=new File("../CalProbe/lib/armeabi").getAbsolutePath();
    check(Modes.layout("ILCE-7",on,dl).endsWith(Modes.LAYOUT),"layout");
    String[][] bad={{"ILCE-7",on.replace("8Gb","4Gb"),dl},{"ILCE-7",null,dl},{"ILCE-7",on,"build"},{"ILCE-6500",on,dl},{"ILCE-6300",on,dl},{null,on,dl}};
    for(String[] x:bad){boolean no=false;try{Modes.layout(x[0],x[1],x[2]);}catch(Exception e){no=true;}check(no,"wrong layout accepted "+x[0]+" "+x[1]);}
    // A fixed white balance, and an old check value that is none.
    check(LookFile.white(0x157C4257)==5500&&LookFile.white(0)==0&&LookFile.white(0x12345678)==0&&LookFile.white(0x157D4257)==0,"white balance of a look");
    FileNotFoundException none=new FileNotFoundException("x");
    check(LookFile.why("Gold 200.alt",none).contains("A-Z")&&!LookFile.why("GOLD200.ALT",none).contains("A-Z")&&!LookFile.why("Gold 200.alt",new IOException("x")).contains("A-Z"),"look file names");
    // Two photos and a RAW file that arrive together are confirmed one by one, oldest first.
    File root=Files.createTempDirectory(Paths.get("build/unit"),"card").toFile(),dir=new File(root,"DCIM/101TESTS");dir.mkdirs();
    byte[] jpg={-1,-40,-1,-64,0,8,8,0,16,0,16,1,-1,-38,0,2,5,5,-1,-39};
    Files.write(new File(dir,"_DSC0001.JPG").toPath(),jpg);
    CardCheck c=new CardCheck(root);
    check(c.verify(16,16)==null,"old photo");
    Files.write(new File(dir,"_DSC0003.JPG").toPath(),jpg);Files.write(new File(dir,"_DSC0002.JPG").toPath(),jpg);
    Files.write(new File(dir,"_DSC0002.ARW").toPath(),new byte[]{73,73,42,0});
    check(c.verify(16,16)==null&&"101TESTS/_DSC0002.JPG".equals(c.verify(16,16)),"first "+c.reason);
    c.advance("101TESTS/_DSC0002.JPG");
    check(c.raw("101TESTS/_DSC0002.JPG")==null&&c.raw("101TESTS/_DSC0002.JPG")==null,"a RAW that only pauses");Thread.sleep(2100);
    check("_DSC0002.ARW 4 bytes".equals(c.raw("101TESTS/_DSC0002.JPG")),"raw");
    check(c.verify(16,16)==null&&"101TESTS/_DSC0003.JPG".equals(c.verify(16,16)),"second");
    c.advance("101TESTS/_DSC0003.JPG");check(c.verify(16,16)==null&&c.raw("101TESTS/_DSC0003.JPG")==null,"nothing left");
    // A damaged photo does not stand in the way of the next one.
    Files.write(new File(dir,"_DSC0004.JPG").toPath(),Arrays.copyOf(jpg,15));Files.write(new File(dir,"_DSC0005.JPG").toPath(),jpg);
    check(c.verify(16,16)==null&&c.verify(16,16)==null&&c.last.endsWith("_DSC0004.JPG"),"damaged photo "+c.last);c.skip();
    check(c.verify(16,16)==null&&"101TESTS/_DSC0005.JPG".equals(c.verify(16,16)),"photo after a damaged one "+c.last+" "+c.reason);c.advance("101TESTS/_DSC0005.JPG");
    c.skip();check(c.verify(16,16)==null&&c.last.equals(""),"nothing to skip");
    Shooter.Plan one=new Shooter.Plan(),two=one.copy();two.lut=true;check(one.same(two),"RAW-LUT counts only with RAW");
    one.raw=two.raw=true;check(!one.same(two)&&About.of(one)==About.BOTH&&About.of(two)==About.LUT,"plan with RAW");
    fronts(root);folder(root);
    // A DNG needs its ring beside the small picture in 850 rows of 12000 bytes, the third size in PackedLut.USE.
    check(850*12000>=RawLook.EVEN+Pieces.SMALL,"no room for a DNG");
    // The closed viewer reads the list once and leaves the card alone from then on, whatever happens.
    check(!Viewer.rests(false,false,0)&&Viewer.rests(false,false,1),"first list only while no photo waits");
    check(Viewer.rests(false,true,0)&&Viewer.rests(false,true,3),"closed viewer stays off the card");
    check(!Viewer.rests(true,true,3)&&!Viewer.rests(true,false,0),"open viewer goes on during saves");
    photos(root);
    looks(root);
    samples(root);
    ProcessTest.run(root);
    System.out.println("PASS layout, looks, samples, photos on the card");
 }
}
