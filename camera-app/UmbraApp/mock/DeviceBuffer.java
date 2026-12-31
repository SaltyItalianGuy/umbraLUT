// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware;
public class DeviceBuffer extends DeviceMemory {
 public byte[] data;int area=-1;
 /** Set instead of data for a kept photo. */
 public java.nio.ByteBuffer big;long home;
 private java.nio.ByteBuffer at(int from,int n){java.nio.ByteBuffer b=big.duplicate();b.position(from);b.limit(from+n);return b;}
 /** Android 2.3 copies between two such buffers through a new array of the whole size. The camera does not, and thousands of
     those arrays locked up the emulator's Java after 47 and 58 photos. So the simulation copies in parts, through one array for each thread. */
 private static final ThreadLocal<byte[]> PART=new ThreadLocal<byte[]>(){protected byte[] initialValue(){return new byte[65536];}};
 private static void copy(java.nio.ByteBuffer from,java.nio.ByteBuffer to,int n){byte[] p=PART.get();while(n>0){int k=Math.min(n,p.length);from.get(p,0,k);to.put(p,0,k);n-=k;}}
 public boolean pooled;
 public int getSize(){return big!=null?big.capacity():data.length;}
 public int write(byte[] b){System.arraycopy(b,0,data,0,data.length);return data.length;}
 public int read(byte[] b){System.arraycopy(data,0,b,0,data.length);return data.length;}
 public void write(java.nio.ByteBuffer b,int n,int at){if(big!=null){copy(b.duplicate(),at(at,n),n);return;}b.get(data,at,n);}
 public int read(byte[] b,int at,int n,int from){if(big!=null){at(from,n).get(b,at,n);return n;}System.arraycopy(data,from,b,at,n);return n;}
 public int read(java.nio.ByteBuffer b,int n,int from){if(big!=null){copy(at(from,n),b,n);return n;}b.put(data,from,n);return n;}
 public void release(){DSP.all.remove(this);DSP.areas.give(area);area=-1;if(pooled)DSP.live--;pooled=false;if(home!=0)DSP.nativeCall("drop",home);home=0;big=null;}
}
