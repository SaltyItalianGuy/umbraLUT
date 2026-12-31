// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;
import java.io.*;
import java.util.regex.Pattern;

/** Sony's own memory table for a body, read from that camera. For other cameras later. On the a7 SonyMap does this. */
final class BodyMap {
 static final String DIR="/system/etc/memmap";
 /** How every table begins: 0, 0xffff, 0xffffffff, low byte first. chip/areas.py writes the same. */
 private static final byte[] START={0,0,0,0,-1,-1,0,0,-1,-1,-1,-1};
 /** The lowest revision that may be used. Sony Picture Effect+ skips the first ones of these, and on an a6300 one of them stalls. */
 static int lowest(String memory,int pixels){
    return "ILDCSC_MUSASHI8Gb".equals(memory)&&(pixels==24||pixels==36)
       ||pixels==20&&("ILDCSC_MUSASHI4Gb".equals(memory)||"DSCSC_KOJIRO4Gb".equals(memory)||"DSCSC_MUSASHI4Gb".equals(memory))?1:0;
 }
 /** The highest revision for exactly this memory and these megapixels, or null: this camera has none that may be used. */
 static String select(String memory,String pixels,String[] names){
    if(memory==null||!memory.matches("[A-Za-z0-9_]{1,64}")||pixels==null||!pixels.matches("[1-9][0-9]?")||Integer.parseInt(pixels)>60||names==null)return null;
    Pattern form=Pattern.compile("lib"+memory+pixels+"m_PictureEffectPlus_00_([0-9][0-9])\\.so");
    int best=lowest(memory,Integer.parseInt(pixels))-1;String name=null;
    for(String n:names){java.util.regex.Matcher m=form.matcher(n);if(m.matches()&&Integer.parseInt(m.group(1))>best){best=Integer.parseInt(m.group(1));name=n;}}
    return name;
 }
 /** The file, when it lies in dir itself and looks like such a table. That doesn't prove that it fits the camera. */
 static File check(File dir,String name)throws IOException{
    File f=new File(dir,name).getCanonicalFile();
    if(!f.getName().equals(name)||!dir.getCanonicalFile().equals(f.getParentFile())||!f.isFile())throw new IOException("Map outside its folder");
    long n=f.length();if(n<20||n>65536||(n&3)!=0)throw new IOException("Map with a wrong size, "+n);
    byte[] b=new byte[START.length];DataInputStream in=new DataInputStream(new FileInputStream(f));try{in.readFully(b);}finally{in.close();}
    if(!java.util.Arrays.equals(b,START))throw new IOException("Not a map");
    return f;
 }
 /** For MEMORY_MAP_FILE. Sony's service sees the files from outside Android. */
 static String forSony(File f){return "/android"+f.getPath();}
}