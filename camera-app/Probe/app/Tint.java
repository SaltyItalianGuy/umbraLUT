// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.*;

/** A look from the card, or the built-in one when the card has none. It is loaded and checked before the camera opens, so that nothing has to be read or reserved while a photo waits. */
final class Tint {
 final String name;final long table;final int kind;
 /** The fast loop agrees with the plain one for this table. */
 final boolean fast;
 private Tint(String name,long table)throws Exception{this.name=name;this.table=table;kind=PackedLut.kind(table);fast=Direct.fast(table,kind);}
 static Tint load(final Kit k)throws Exception{
    File dir=new File(k.card.root,"UMBRA");List<LookFile> all=LookFile.list(dir,k.log,new ArrayList<String[]>());
    if(all.isEmpty()){
       k.step("copy the built-in look");
       if(Builtin.put(k.screen.getAssets(),k.card,k.log,new Builtin.App(){public boolean ends(){return k.stopped();}}))all=LookFile.list(dir,k.log,new ArrayList<String[]>());
       k.check();
    }
    if(all.isEmpty()){k.ask("This test needs a look on the card. Put one on it with Umbra Lab, then start the test again.");throw new Stopped();}
    LookFile f=all.get(0);long p=f.load();Tint t=null;
    try{t=new Tint(f.fileName,p);}finally{if(t==null)PackedLut.give(p);}
    k.put("look",t.name+" kind="+t.kind+" fast="+t.fast);return t;
 }
 /** What the plain code makes of these rows. row: where the first one lies in the photo. */
 byte[] plain(byte[] rows,int row)throws Exception{
    ByteBuffer b=ByteBuffer.allocateDirect(rows.length);b.put(rows);
    if(!Direct.tint(table,b,rows.length,Mapped.LINE,row,kind,false))throw new java.io.IOException("Plain look refused");
    byte[] r=new byte[rows.length];b.clear();b.get(r);return r;
 }
 void close(){PackedLut.give(table);}
}
