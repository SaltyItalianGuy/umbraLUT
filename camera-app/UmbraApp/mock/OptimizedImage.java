// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.graphics;
public class OptimizedImage extends com.sony.scalar.hardware.DeviceMemory{
 public int w=640,h=480;
 /** The memory of a small picture. */
 public byte[] px;
 /** Another layout than the a7's: canvas width and height, offset x and y, bytes before the first row, bytes in all. Null: the a7's. */
 public int[] frame;
 /** The size and layout in A7PROBE/FRAME, eight numbers. Without that file nothing changes. */
 public void shape(){
    java.io.File f=new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/FRAME");if(!f.exists())return;
    try{java.util.Scanner s=new java.util.Scanner(f);w=s.nextInt();h=s.nextInt();int[] n=new int[6];for(int i=0;i<6;i++)n[i]=s.nextInt();s.close();frame=n;}catch(java.io.IOException e){throw new IllegalStateException(e);}
 }
 public int getWidth(){return w;}
 public int getHeight(){return h;}
 public int getImageFormat(){return 17;}
 public boolean odd,gone,counted,keep;public Runnable give;public Object from;
 public boolean isValid(){return !gone;}
 public void release(){if(gone)throw new IllegalStateException("released twice");gone=true;if(realAt!=0){real=null;com.sony.scalar.hardware.DSP.forget(realAt);realAt=0;}if(give!=null)give.run();if(counted)synchronized(com.sony.scalar.hardware.CameraSequence.class){com.sony.scalar.hardware.CameraSequence.held--;}System.out.println("MOCK image released");}
 public java.nio.ByteBuffer getByteBuffer(){
    if(new java.io.File(android.os.Environment.getExternalStorageDirectory(),"A7PROBE/HANDLE").exists())return null;
    return java.nio.ByteBuffer.allocate(640*480*2).asReadOnlyBuffer();
 }
}
