// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import android.os.Environment;

import java.io.*;
import java.util.*;

final class Sd {
 static String read(String path){
   try{
     BufferedReader in=new BufferedReader(new FileReader(path));
     try{return in.readLine();}finally{in.close();}
   }catch(Exception e){return null;}
 }
 static boolean sony(){
   try{Class.forName("com.sony.scalar.provider.AvindexStore");return true;}
   catch(Exception e){return false;}catch(LinkageError e){return false;}
 }
 // Never request an internal or virtual media ID.
 static String sonyId(){
   try{
      Class<?> store=Class.forName("com.sony.scalar.provider.AvindexStore");
      String[] ids=(String[])store.getMethod("getExternalMediaIds").invoke(null);
      if(ids!=null)for(String id:ids)if(id!=null&&id.length()>0&&!id.equals("internal")&&!id.equals("virtual"))return id;
   }catch(Exception ignored){}catch(LinkageError ignored){}
   return "external";
 }
 static int sonyType(){
    try{
       Class<?> store=Class.forName("com.sony.scalar.provider.AvindexStore");
       Object info=store.getMethod("getMediaInfo",String.class).invoke(null,sonyId());
       if(info!=null)return (Integer)Class.forName("com.sony.scalar.media.MediaInfo").getMethod("getMediaType").invoke(info);
    }catch(Exception ignored){}catch(LinkageError ignored){}
    return 0;
 }
 static File[] roots(){
   return new File[]{Environment.getExternalStorageDirectory(),new File("/mnt/sdcard"),new File("/sdcard"),new File("/storage/sdcard0")};
 }
 static final class Session {
   File root;String volume,diagnostic,error,mediaId;
   volatile boolean removed;Runnable onRemoval;
   Session(){
     for(File f:roots()){
       if(f==null||!new File(f,"DCIM").isDirectory())continue;
       try{
         volume=verify(f,true);root=f;mediaId=sonyId();error=null;return;
       }catch(IOException e){if(error==null)error=e.getMessage();}
     }
     if(error==null)error="Insert SD with DCIM";
   }
 }
 static String[] mount(String path)throws IOException{
    String[] match=null;
    BufferedReader in;
    try{in=new BufferedReader(new FileReader("/proc/mounts"));}
    catch(FileNotFoundException e){return null;}catch(SecurityException e){return null;}
    try{
       String line;
       while((line=in.readLine())!=null){
          String[] a=line.split(" +");
          if(a.length<4)continue;
          if(a[1].equals(path))match=a;
          if(a[1].equals(path+"/A7PROBE")||a[1].startsWith(path+"/A7PROBE/")||
             a[1].equals(path+"/DCIM")||a[1].startsWith(path+"/DCIM/"))throw new IOException("Nested mount on card");
       }
    }finally{in.close();}
    return match;
 }
 static String verify(File root,boolean write)throws IOException{
    if(root==null||!new File(root,"DCIM").isDirectory())throw new IOException("Insert SD with DCIM");
    String path=root.getCanonicalPath();
    if(path.equals("/")||path.startsWith("/data/")||path.startsWith("/storage/emulated")||path.startsWith("/system/"))throw new IOException("Internal path blocked");
    boolean declared=path.equals(Environment.getExternalStorageDirectory().getCanonicalPath());
    boolean known=path.equals("/mnt/sdcard")||path.equals("/sdcard")||path.equals("/storage/sdcard0");
    if(!known&&!declared)throw new IOException("Unknown SD path");
    String state=Environment.getExternalStorageState();
    if(write&&Environment.MEDIA_MOUNTED_READ_ONLY.equals(state))throw new IOException("SD read-only");
    boolean mounted=Environment.MEDIA_MOUNTED.equals(state)||!write&&Environment.MEDIA_MOUNTED_READ_ONLY.equals(state);
    boolean normal=declared&&mounted&&Environment.isExternalStorageRemovable();
    int media=sonyType();
    if(media==2)throw new IOException("SD card required");
    String[] parts=mount(path);
    String device=parts==null?"":parts[0],fs=parts==null?"":parts[2];
    String node=device.substring(device.lastIndexOf('/')+1);
    String sys=null,cid=null;boolean physical=false;
    if(node.matches("[0-9]+:[0-9]+"))sys="/sys/dev/block/"+node;
    else if(node.matches("mmcblk[0-9]+(p[0-9]+)?"))sys="/sys/block/"+node.split("p")[0];
    if(sys!=null){
       String type=read(sys+"/device/type");
       if(type==null){sys+="/..";type=read(sys+"/device/type");}
       if(type!=null&&!"SD".equals(type))throw new IOException("Non-SD device");
       physical="SD".equals(type);cid=read(sys+"/device/cid");
    }
    boolean layout=new File(root,"AVF_INFO").isDirectory()||new File(root,"PRIVATE/SONY").isDirectory()||
       new File(root,"JPEGCAM/DEVICE.TXT").isFile()||new File(root,"MP_ROOT").isDirectory();
    boolean sonyCard=media==1||sony()&&normal&&layout&&known&&parts!=null;
    if(parts==null){
       if(media!=1||!known||!layout)throw new IOException("No verified SD volume");
       device="Sony-"+sonyId();
    }else if(!MountPolicy.allowed(device,fs,parts[3],write,normal,sonyCard,known||declared,physical))
       throw new IOException(write&&!MountPolicy.rw(parts[3])?"Read-only SD":"SD check: "+fs);
    if(write&&!root.canWrite())throw new IOException("SD is write protected");
    return device+"|"+path+(cid==null?"":"#"+cid);
 }
 static File folder(File root,String expected,long needed,String relative)throws IOException{
    if(root==null||expected==null)throw new IOException("SD changed: reopen app");
    File dir=new File(root,relative);
    String wanted=root.getCanonicalPath()+"/"+relative;
    if(!wanted.equals(dir.getCanonicalPath()))throw new IOException("SD path changed");
    if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("SD write denied");
    if(!wanted.equals(dir.getCanonicalPath()))throw new IOException("SD changed");
    return dir;
 }
 static File edits(File root,String expected,long needed)throws IOException{
    return folder(root,expected,needed,"A7GRADE/EDITS");
 }
 static File temporary(File dir)throws IOException{
    long seed=System.currentTimeMillis()%1000000;
    for(int i=0;i<1000;i++){
       File f=new File(dir,String.format(Locale.US,"AG%06d.TMP",(seed+i)%1000000));
       if(f.createNewFile())return f;
    }
    throw new IOException("Cannot create SD file");
 }
}


