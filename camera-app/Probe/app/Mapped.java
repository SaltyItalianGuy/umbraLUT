// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;

/** Direct access to memory that Sony's software gave to this app, as the looks of umbraLUT use it (engine/Direct.java). It must be closed
    before that memory is saved or given back, and only after every thread that uses it has ended. */
final class Mapped {
 static final int LINE=BufferTest.LINE,STEP=2*BufferTest.STRIDE,HIGH=PackedLut.H;
 final long p;final int bytes;private boolean closed;
 /** address: exactly as Sony reports it. */
 Mapped(Object memory,int address,int bytes)throws Exception{
    this.bytes=bytes;
    if(simulated()){Method m=Shooter.cls(Shooter.HW+"DSP").getMethod("pretend",Shooter.cls(Shooter.HW+"DeviceMemory"));p=Direct.pretend((Long)m.invoke(null,memory),bytes);}
    else p=Direct.map(address,bytes);
 }
 static boolean simulated(){try{Shooter.cls(Shooter.HW+"Areas");return true;}catch(ClassNotFoundException e){return false;}}
 /** Rows of LINE bytes that begin STEP bytes apart. Row 0 at byte 0. */
 byte[] rows(int row,int count)throws Exception{
    ByteBuffer b=ByteBuffer.allocateDirect(count*LINE);
    if(!Direct.take(p,row*STEP,STEP,LINE,count,b,0))throw new java.io.IOException("Direct read refused");
    byte[] r=new byte[count*LINE];b.clear();b.get(r);return r;
 }
 /** The loop of umbraLUT on some rows. todo: 1 read, 2 look, 4 write. */
 void pass(int row,int count,Tint look,int todo,boolean fast,long[] ns)throws Exception{
    if(!Direct.rows(p,row*STEP,STEP,p,row*STEP,STEP,LINE,count,look==null?0:look.table,row,look==null?0:look.kind,todo,2,fast,ns))throw new java.io.IOException("Direct rows refused");
 }
 synchronized void close(){if(!closed){closed=true;Direct.unmap(p);}}
}
