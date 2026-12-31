// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.lang.reflect.Method;
import java.nio.*;

/** One link to the image chip with the copy program, its own start table and its own settings. Two links can copy at the same
    time (0.64). Source and target must lie completely inside the two buffers that are named for the copy: rows outside of them
    end up in another buffer while the chip still reports success (0.63, 0.64). So every copy is checked for that here. */
final class Link extends BufferTest {
 /** A piece of chip memory, with its address and size. */
 static final class Place{final Object buffer;final int base,size;Place(Object b,int base,int size){buffer=b;this.base=base;this.size=size;}}
 private Method bind,run,write,read;
 private final ByteBuffer head=ByteBuffer.allocateDirect(OFFSET).order(ByteOrder.nativeOrder());
 private final byte[] one=new byte[1];
 /** Time inside the chip calls. */
 long chip;
 Link(String dir,Object camera,Trace log)throws Exception{
    super(null,log);
    try{
       dsp=d.getMethod("createProcessor",String.class).invoke(null,"sony-di-dsp");require(dsp!=null,"No image chip");
       d.getMethod("setProgram",String.class).invoke(dsp,path(dir));
       int id=(Integer)d.getMethod("getPropertyAsInt",String.class).invoke(dsp,"program-descriptor");require(id!=-1,"Missing descriptor");
       setup=ByteBuffer.allocate(2048).order(ByteOrder.LITTLE_ENDIAN).putInt(id).array();table(camera);
       bind=d.getMethod("setArg",Integer.TYPE,mem);run=d.getMethod("execute");
       write=buf.getMethod("write",ByteBuffer.class,Integer.TYPE,Integer.TYPE);
       read=buf.getMethod("read",byte[].class,Integer.TYPE,Integer.TYPE,Integer.TYPE);
    }catch(Exception e){close();throw e;}
 }
 Place place(Object b,int size)throws Exception{return new Place(b,addr(b,size),size);}
 private static int span(Place p,int at,int width,int rows,int step)throws Exception{
    long n=(rows-1L)*2*step+2L*width;
    require(at>=0&&step>=0&&at+n<=p.size,"Copy outside its buffer");return (int)n;
 }
 /** Whole rows. The settings sit in the first 1024 bytes of set. from and to are byte positions, width and steps are in pixels of
     two bytes. A step of 0 in the source repeats its first row. */
 void copy(Place set,Place a,int from,Place b,int to,int width,int rows,int stepA,int stepB)throws Exception{
    require(rows>0&&width>0&&stepB>=width&&(stepA==0||stepA>=width),"Copy size");
    int n=span(a,from,width,rows,stepA),m=span(b,to,width,rows,stepB);
    require(apart(set.base,OFFSET,a.base+from,n)&&apart(set.base,OFFSET,b.base+to,m)&&apart(a.base+from,n,b.base+to,m),"Overlapping copy");
    head.clear();head.putInt(a.base+from).putInt(b.base+to).putInt(width).putInt(rows).putInt(0).putInt(stepA).putInt(stepB).putInt(set.base+STATUS);
    while(head.position()<OFFSET)head.put((byte)0);head.put(STATUS,(byte)-1);head.rewind();
    write.invoke(set.buffer,head,OFFSET,0);io(boot,"write",setup);
    Object[] x={boot,set.buffer,a.buffer,b.buffer,set.buffer};for(int i=0;i<5;i++)bind.invoke(dsp,i,x[i]);
    long t=System.nanoTime();
    require(Boolean.TRUE.equals(run.invoke(dsp)),"Copy failed");
    chip+=System.nanoTime()-t;
    one[0]=-1;read.invoke(set.buffer,one,0,1,STATUS);require(one[0]==0,"Copy status "+(one[0]&255));
 }
}
