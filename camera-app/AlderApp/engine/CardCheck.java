// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.alder.intercept;

import java.io.*;
import java.util.*;

class CardCheck {
 final File dcim;
 final HashSet<String> before=new HashSet<String>();
 String last="",reason="No new JPEG";
 long size;
 private long rawSize=-1;private long rawSince;
 /** The sensor's data in every ARW of the a7. */
 static long FULL=24337152;
 private long seen=-1;private int same;
 /** The ARW of the oldest new photo is complete, whether or not its JPEG is: full size, no longer growing, a header and data at its end. */
 String rawDone()throws IOException{
    File j=scan(false);if(j==null)return null;
    String n=j.getName();File f=new File(j.getParentFile(),n.substring(0,n.lastIndexOf('.'))+".ARW");
    long size=f.length();
    if(size<FULL||size!=seen){seen=size;same=0;return null;}
    if(++same<2)return null;
    RandomAccessFile in=new RandomAccessFile(f,"r");
    try{
       byte[] h=new byte[4],e=new byte[(int)Math.min(4096,size)];in.readFully(h);in.seek(size-e.length);in.readFully(e);
       if(h[0]!='I'||h[1]!='I'||h[2]!=42)return null;
       for(byte b:e)if(b!=0){seen=-1;return f.getName()+" "+size+" bytes, JPEG so far "+j.length();}
       return null;
    }finally{in.close();}
 }
 /** Name and size of the ARW next to a saved JPEG once its size has stopped changing, else null. */
 String raw(String key)throws IOException{
    File f=new File(dcim,key.substring(0,key.lastIndexOf('.'))+".ARW");
    long n=f.length();
    if(n==0||n!=rawSize){rawSize=n;rawSince=System.nanoTime();return null;}
    // The camera pauses while it writes: on the a7 a RAW stood at 4 MB for a moment and counted as finished (0.11).
    if(n<FULL&&System.nanoTime()-rawSince<2000000000L)return null;
    FileInputStream in=new FileInputStream(f);
    try{int a=in.read(),b=in.read(),c=in.read();if(a!='I'||b!='I'||c!=42)throw new IOException("RAW header "+a+" "+b+" "+c);}finally{in.close();}
    return f.getName()+" "+n+" bytes";
 }
 CardCheck(File root)throws IOException{
    dcim=new File(root,"DCIM");
    if(!dcim.getCanonicalFile().getParentFile().equals(root.getCanonicalFile()))throw new IOException("Unexpected DCIM path");
    scan(true);
 }
 /** The name after the last photo in Sony's count, or null. */
 private String next;
 private static String after(String key){
    int e=key.lastIndexOf('.');if(e<4||!key.substring(e-4,e).matches("[0-9]{4}"))return null;
    int n=Integer.parseInt(key.substring(e-4,e))+1;return n>9999?null:key.substring(0,e-4)+String.format(Locale.US,"%04d",n)+key.substring(e);
 }
 /** The oldest new photo. The folders are only listed when the next one in the count is not there. */
 File scan(boolean first)throws IOException{
    if(!first&&next!=null&&!before.contains(next)){File f=new File(dcim,next);if(f.isFile())return f;}
    File[] folders=dcim.listFiles();
    if(folders==null)throw new IOException("Cannot list DCIM");
    File found=null;
    for(File dir:folders){
       if(!dir.isDirectory()||!dir.getName().matches("[0-9]{3}.*"))continue;
       if(!dir.getCanonicalFile().getParentFile().equals(dcim.getCanonicalFile()))continue;
       String[] names=dir.list();
       if(names==null)throw new IOException("Cannot list photo directory");
       for(String name:names){
          String u=name.toUpperCase(Locale.US);
          if(!u.endsWith(".JPG")&&!u.endsWith(".JPEG"))continue;
          String key=dir.getName()+"/"+name;
          if(first){before.add(key);continue;}
          if(before.contains(key))continue;
          File f=new File(dir,name);
          if(!f.isFile()||!f.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile()))continue;
          if(found==null||key.compareTo(found.getParentFile().getName()+"/"+found.getName())<0)found=f;
       }
    }
    return found;
 }
 private File watched,oldest;private long listed=-1,listedAt;
 long names(File dir){try{return PackedLut.names(dir.getPath());}catch(LinkageError onlyOnThePc){return -1;}}
 /** The oldest new JPEG. RAW-LUT asks every 15 ms, and every list of a full folder made thousands of strings for Java to clean up. So it is
     only made again when the names in the photo folder have changed, and twice a second in case a new folder came. */
 private File oldest()throws IOException{
    if(watched==null)watched=folder();long n=watched==null?-1:names(watched),t=System.nanoTime();
    if(n==-1||n!=listed||t-listedAt>500000000L){oldest=scan(false);listed=n;listedAt=t;}
    return oldest;
 }
 private volatile File latest;
 /** The folder Sony puts photos in, as far as it is known. null on a card without photos. */
 File folder()throws IOException{
    if(latest!=null)return latest;
    File r=null;File[] all=dcim.listFiles();
    if(all!=null)for(File d:all)if(d.isDirectory()&&d.getName().matches("[0-9]{3}.*")&&(r==null||d.getName().compareTo(r.getName())>0))r=d;
    return r;
 }
 void advance(String key){
    latest=new File(dcim,key).getParentFile();
    before.add(key);rawSize=-1;watched=null;listed=-1;
    last="";size=0;reason="No new JPEG";
 }
 /** The file that could not be confirmed is not looked at again, or every later photo would be compared with it. */
 void skip(){if(last.length()>0)advance(last);}
 String verify(int width,int height)throws IOException{
    File file=oldest();
    if(file==null)return null;
    String key=file.getParentFile().getName()+"/"+file.getName();
    if(!key.equals(last)||size!=file.length()||size==0){
       last=key;size=file.length();reason="Waiting for file to settle";return null;
    }
    FileInputStream in=new FileInputStream(file);
    try{
       JpegCheck j=new JpegCheck();j.check(in,width,height,size);
       if(file.length()!=size||j.length!=size){reason="Length changed";return null;}
       return key;
    }catch(IOException e){reason=e.getMessage();return null;}
    finally{in.close();}
 }
}
