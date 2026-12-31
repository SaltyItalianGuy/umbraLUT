// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;

/** One photo of any size, and what is known about other bodies. No camera, no Sony file. */
public class BodyTest {
 private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 private static String no(int w,int h,int[] n){try{Frame f=new Frame(n);f.check(w,h);f.fits();return "";}catch(IOException e){return e.getMessage();}}
 private static String no(int... n){return no(n[0],n[1],n);}
 private static void frames(){
    final int M=50331648,A=0x10000000;
    check(no(6000,4000,6064,4000,0,0,0,M,A).equals(""),"a7");
    Frame f=new Frame(6000,4000,6064,4000,0,0,0,M,A);check(f.bytes()==M&&f.step()==12128&&f.line()==12000&&f.first()==0,"a7 numbers");
    check(no(3936,2624,4016,2624,0,0,0,M,A).equals(""),"a7 II, APS-C");
    check(no(3936,2624,4016,2700,8,20,1024,M,A).equals("")&&new Frame(3936,2624,4016,2700,8,20,1024,M,A).first()==1024+20*8032+16,"offsets");
    check(no(4240,2832,4240,2832,0,0,0,2*4240*2832,A).equals(""),"no gap at all");
    check(no(4240,2832,4240,2832,0,0,0,2*4240*2832-1,A).contains("fit in its memory"),"one byte short");
    // An address with its highest bit set is a negative number.
    check(Integer.parseInt("-2128396288")==0x81234000&&no(6000,4000,6064,4000,0,0,0,M,0x81234000).equals(""),"negative address");
    for(int a:new int[]{0,A+4,0xfffff000})check(no(6000,4000,6064,4000,0,0,0,M,a).equals("Address"),"address "+a);
    check(no(7360,4912,7424,4912,0,0,0,75497472,A).startsWith("Too wide"),"a7R");
    check(no(6144,4096,6144,4096,0,0,0,M,A).equals("")&&no(6144,4100,6144,4100,0,0,0,67108864,A).startsWith("Too large"),"48 MB");
    f=new Frame(5472,3648,5536,3648,0,0,0,67108864,A);check(f.bytes()==(2*5536*3647+10944+4095)/4096*4096&&f.bytes()<M,"only as far as the picture");
    check(no(6002,4000,6064,4000,0,0,0,M,A).contains("multiple of 4"),"width");
    check(no(6000,4000,6066,4000,0,0,0,M,A).contains("multiple of 8")&&no(6000,4000,6064,4000,0,0,4,M,A).contains("multiple of 8")&&no(6000,4000,6064,4000,1,0,6,M,A).contains("Place"),"start of the rows");
    check(no(6000,4000,5984,4000,0,0,0,M,A).contains("canvas")&&no(6000,4000,6064,4000,66,0,0,M,A).contains("canvas")&&no(6000,4000,6064,4000,0,1,0,M,A).contains("canvas"),"canvas");
    check(no(6000,4000,6064,4000,-4,0,0,M,A).contains("Place")&&no(-1,-1,-1,-1,-1,-1,-1,-1,-1).startsWith("Picture")&&no(6000,4000,6064,4000,0,0,0,-1,A).contains("fit in its memory"),"below 0");
    check(no(640,480,new int[]{6000,4000,6064,4000,0,0,0,M,A}).startsWith("Picture is 640x480"),"other size than the picture");
    // Sums that would come out small in 32 bits.
    check(no(6000,400000,6064,400000,0,0,0,M,A).contains("fit in its memory")&&no(4,1,1<<30,3,0,2,0,M,A).contains("fit in its memory")&&no(6000,4000,6064,Integer.MAX_VALUE,64,Integer.MAX_VALUE,0,M,A).contains("canvas"),"overflow");
    int[] n={6000,4000,6064,4000,0,0,0,M,A};f=new Frame(n);check(f.equals(new Frame(n)),"same frame");
    for(int i=0;i<9;i++){int[] x=n.clone();x[i]++;check(!f.equals(new Frame(x)),"change of number "+i);}
 }
 private static String map(int r){return "libILDCSC_MUSASHI8Gb24m_PictureEffectPlus_00_0"+r+".so";}
 private static void bodies(){
    Set<String> could=new TreeSet<String>(),large=new TreeSet<String>();int looked=0;
    for(Bodies.Body b:Bodies.ALL){
       check(Bodies.find(b.model)==b,"twice "+b.model);if(b.memory==null){check(b.why("9.99").startsWith("Nobody"),b.model);continue;}
       looked++;String own=b.revision<0?"none":"lib"+b.memory+b.pixels+"m_PictureEffectPlus_00_0"+b.revision+".so";
       // The same answer from the table and from the names on that camera.
       String got=BodyMap.select(b.memory,""+b.pixels,new String[]{"lib"+b.memory+b.pixels+"m_LightShaft_00_09.so",own,"libunknown20m_PictureEffectPlus_00_03.so"});
       String why=b.why(b.firmware);check(own.equals(got)==(why.equals("")||why.contains("too large"))&&(got==null||got.equals(own)),"map of "+b.model+" "+got+" / "+why);
       if(why.equals(""))could.add(b.model);if(why.contains("too large"))large.add(b.model);
    }
    check(looked==20&&could.toString().equals("[DSC-RX100M3, DSC-RX100M4, DSC-RX100M5, DSC-RX10M2, ILCE-6500, ILCE-7, ILCE-7S, ILCE-7SM2]")&&large.toString().equals("[ILCE-7R, ILCE-7RM2]"),"bodies "+could+large);
    check(Bodies.find("ILCE-6300").why("2.01").contains("stall")&&Bodies.find("ILCE-6000").why("3.21").startsWith("No Picture")&&Bodies.find("ILCE-7M3")==null,"reasons");
    check(Bodies.find("ILCE-6500").why("1.05").startsWith("Firmware older")&&Bodies.find("ILCE-6500").why(null).startsWith("Firmware older")&&Bodies.find("ILCE-6500").why("2.00").equals(""),"firmware");
    check(Bodies.older("2.4","2.10")&&!Bodies.older("2.10","2.10")&&!Bodies.older("3.1","2.10")&&Bodies.older("2.10.1","2.10")&&Bodies.older(null,"2.10")&&Bodies.older("","2.10"),"versions");
    size("6000x4000,6000x3376,3936x2624,3936x2216,3008x2000,3008x1688",24,6000,4000);
    size("7360x4912,7360x4144,4800x3200,4800x2704,3680x2456,3680x2072",36,7360,4912);
    size("7952x5304,7952x4472,5168x3448,5168x2912,3984x2656,3984x2240",42,7952,5304);
    size("junk, 5184x3888,3936x2624x1",20,5184,3888);
    check(Bodies.size("6000x3376,3936x2624",24)==null&&Bodies.size(null,24)==null&&Bodies.size("6000x4000",42)==null,"no fitting size");
 }
 private static void size(String s,int mp,int w,int h){int[] x=Bodies.size(s,mp);check(x!=null&&x[0]==w&&x[1]==h,"size of "+s);}
 private static String bad(File dir,String name,byte[] b)throws IOException{
    if(b!=null)Files.write(new File(dir,name).toPath(),b);
    try{BodyMap.check(dir,name);return "";}catch(IOException e){return e.getMessage();}
 }
 private static void maps(File root)throws IOException{
    String m="ILDCSC_MUSASHI8Gb";
    check(map(2).equals(BodyMap.select(m,"24",new String[]{map(1),map(2),map(0)}))&&map(2).equals(BodyMap.select(m,"24",new String[]{map(2),map(1)})),"highest revision");
    check(BodyMap.select(m,"24",new String[]{map(0)})==null,"a6300");
    check(BodyMap.select("DSCSC_MUSASHI8Gb","42",new String[]{"libDSCSC_MUSASHI8Gb20m_PictureEffectPlus_00_01.so"})==null,"other megapixels");
    for(String[] x:new String[][]{{"../x","24"},{"","24"},{null,"24"},{m,""},{m,"100"},{m,"024"},{m,"61"},{m,null}})check(BodyMap.select(x[0],x[1],new String[]{"lib"+x[0]+x[1]+"m_PictureEffectPlus_00_01.so"})==null,"accepted "+x[0]+" "+x[1]);
    check(BodyMap.select(m,"24",null)==null&&BodyMap.select(m,"24",new String[]{map(2)+".so","x"+map(2),map(2).replace("_02","_2")})==null,"names");
    // The a7 gets the same table as from SonyMap.
    String[] on={"libILDCSC_MUSASHI8Gb24m_LightShaft_00_02.so",map(1),map(2)};check(SonyMap.select(m,"24",on).equals(BodyMap.select(m,"24",on)),"same as SonyMap");
    File dir=new File(root,"memmap");dir.mkdir();byte[] good=Files.readAllBytes(Paths.get("../CalProbe/lib/armeabi/"+Modes.LAYOUT));
    check(bad(dir,"a.so",good).equals("")&&bad(dir,"a.so",Arrays.copyOf(good,20)).equals("")&&bad(dir,"a.so",Arrays.copyOf(good,65536)).equals(""),"good map");
    for(int n:new int[]{0,16,19,21,65540})check(bad(dir,"a.so",Arrays.copyOf(good,n)).contains("size"),"size "+n);
    for(int i=0;i<12;i++){byte[] x=good.clone();x[i]^=1;check(bad(dir,"a.so",x).equals("Not a map"),"start "+i);}
    Files.write(new File(root,"out.so").toPath(),good);
    check(bad(dir,"../out.so",null).contains("outside")&&bad(dir,"none.so",null).contains("outside")&&bad(root,"memmap",null).contains("outside"),"outside");
    try{Files.createSymbolicLink(new File(dir,"link.so").toPath(),new File(root,"out.so").toPath());check(bad(dir,"link.so",null).contains("outside"),"link");}
    catch(IOException e){System.out.println("NOT TESTED: a link out of the map folder, this PC doesn't let it be made");}
 }
 /** Every row once, whatever the height and the number of threads. */
 private static void rows()throws Exception{
    check(Whole.crew(1)==1&&Whole.crew(2)==1&&Whole.crew(3)==2&&Whole.crew(4)==3&&Whole.crew(8)==3,"threads");
    check(Whole.mask(1)==0&&Whole.mask(2)==2&&Whole.mask(3)==6&&Whole.mask(4)==14&&Whole.mask(8)==14,"cores");
    for(final int high:new int[]{4000,3648,2832,2624,3632,1,31,32,33,3999,4001})for(int crew=1;crew<=3;crew++){
       final AtomicIntegerArray done=new AtomicIntegerArray(high);final AtomicInteger begun=new AtomicInteger();
       check(Whole.share(high,crew,new Whole.Work(){void begin(){begun.incrementAndGet();}void rows(int y,int n){check(n>0&&n<=Whole.JOB,"job "+n);for(int i=y;i<y+n;i++)done.incrementAndGet(i);}})==crew&&begun.get()==crew,"threads that ran");
       for(int i=0;i<high;i++)check(done.get(i)==1,"row "+i+" of "+high+" done "+done.get(i)+" times");
    }
    // An error in one thread, and a caller that is interrupted: nobody may still be at work afterwards.
    final AtomicInteger busy=new AtomicInteger();boolean threw=false;Thread.currentThread().interrupt();
    try{Whole.share(200,3,new Whole.Work(){void rows(int y,int n)throws Exception{busy.incrementAndGet();try{Thread.sleep(20);if(y==32)throw new IOException("made");}finally{busy.decrementAndGet();}}});}
    catch(IOException e){threw=e.getMessage().contains("made");}
    check(Thread.interrupted()&&threw&&busy.get()==0,"error in a thread "+busy);
    final AtomicInteger sum=new AtomicInteger();Thread.currentThread().interrupt();
    Whole.share(200,1,new Whole.Work(){void rows(int y,int n)throws Exception{Thread.sleep(10);sum.addAndGet(n);}});
    check(Thread.interrupted()&&sum.get()==200,"interrupted after "+sum+" rows");
 }
 public static void main(String[] a)throws Exception{File root=new File(a[0]);frames();bodies();maps(root);rows();System.out.println("PASS size and place of a photo, other bodies, their maps, rows of a whole photo");}
}
