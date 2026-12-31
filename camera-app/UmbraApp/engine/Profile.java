// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;
import java.util.zip.CRC32;
final class Profile {
 final String name;final int[] m,g;
 /** The check value at the end of the file. A .ALT names its live view file by it. */
 int crc;
 Profile(String n,int[] matrix,int[] curve){name=n;m=matrix;g=curve;}
 static void check(boolean ok)throws IOException{if(!ok)throw new IOException("Invalid ALD profile");}
 static Profile read(File f)throws IOException{return read(new FileInputStream(f),f.getName());}
 static Profile read(InputStream from,String n)throws IOException{
   byte[] data=new byte[2070];
   DataInputStream in=new DataInputStream(from);
   int own;
   try{
     in.readFully(data);CRC32 crc=new CRC32();crc.update(data);
     own=(int)crc.getValue();check(in.readInt()==own&&in.read()==-1);
   }finally{in.close();}
   DataInputStream b=new DataInputStream(new ByteArrayInputStream(data));
   check(b.readInt()==0x414c4431);
   int[] m=new int[9],g=new int[1024];
   for(int i=0;i<9;i++){
     m[i]=b.readShort();
     check(i%4==0?m[i]>=256&&m[i]<=1792:Math.abs(m[i])<=768);
   }
   for(int i=0;i<1024;i++){g[i]=b.readUnsignedShort();check(g[i]<=1023&&(i==0||g[i]>=g[i-1]));}
   Profile p=new Profile(n.substring(0,n.length()-4),m,g);p.crc=own;return p;
 }
}
