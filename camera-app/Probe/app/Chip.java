// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.IOException;

/** The developed photo as a test sees it between developing and saving: its properties, its memory, and copies made by the image chip.
    Everything is closed again before the save. */
final class Chip extends BufferTest {
 /** What every photo in L and 3:2 had until now. */
 static final String USUAL="6064,4000,6000,4000,0,0,0,50331648";
 private static final String[] KEYS={"image-canvas-width","image-canvas-height","image-target-width","image-target-height","image-target-x-offset","image-target-y-offset","image-data-offset","memory-size"};
 private final Kit k;private final Object ex;private Mapped map;
 /** The eight properties, and whether the address is a multiple of 8. */
 String layout="unknown";boolean even;
 Chip(Object image,Kit k,Object ex)throws Exception{
    super(image,k.log);this.k=k;this.ex=ex;
    dsp=d.getMethod("createProcessor",String.class).invoke(null,"sony-di-dsp");require(dsp!=null,"No image chip");
 }
 void describe()throws Exception{
    StringBuilder s=new StringBuilder();for(String x:KEYS)s.append(s.length()==0?"":",").append(prop(image,x));
    even=(prop(image,"memory-address")&7)==0;layout=s.toString();
 }
 Mapped map()throws Exception{
    if(!layout.equals(USUAL))throw new Fail("Another layout: "+layout);
    addr(image,IMAGE);k.step("map");long t=System.nanoTime();
    // A refusal is an answer, not an error of the probe.
    try{map=new Mapped(image,prop(image,"memory-address"),IMAGE);}catch(IOException e){throw new Fail("Direct access refused: "+Trace.why(e));}
    k.put("map_ms",ms(System.nanoTime()-t));return map;
 }
 /** Eight rows from each of these on, as the chip copies them out. The buffer for it is given back at once: a save needs a whole free area. */
 byte[][] copies(int[] from)throws Exception{
    k.step("chip");byte[][] r=new byte[from.length][];
    try{
       open(k.libs(),ex);if(!alloc(size(8),ex))throw new IOException("No buffer for 8 rows");
       for(int i=0;i<from.length;i++){copyOut(from[i],8);r[i]=rows(0,8);k.beat();}
    }catch(IOException e){throw new Fail("The chip did not copy: "+Trace.why(e));}finally{drop();}
    return r;
 }
 void unmap(){if(map!=null)map.close();map=null;}
 void close(){unmap();super.close();}
}
