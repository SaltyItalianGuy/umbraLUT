// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;

/** One way to do the look, from the benchmark library. It may only touch the camera's memory after it gave the same bytes as the plain
    code in this process. D4 writes the fastest one down, and P4 tries it on a photo. */
final class PhotoWay {
 /** The loop of umbraLUT, called through the same library, so that both have the same cost. */
 static final int TODAY=Bench.TODAY;
 private static final int SIZE=Bench.TABLE;
 final int how,chunk;private final long table;private long tiles;
 private PhotoWay(int how,int chunk,long table){this.how=how;this.chunk=chunk;this.table=table;}
 /** Null when it gives other bytes, or cannot run here. table: of kind 15, Bench.TABLE bytes. */
 static PhotoWay open(Kit k,int how,int chunk,long table)throws IOException{
    PhotoWay w=new PhotoWay(how,chunk,table);int bytes=Bench.checkBytes(Mapped.LINE);long work=0;boolean ok=false;
    try{
       work=PackedLut.reserve(bytes);if(work==0)throw new IOException("No memory for the check");
       if((how&Bench.TILED)!=0){w.tiles=PackedLut.reserve(SIZE);if(w.tiles==0)throw new IOException("No memory for the tiles");int r=Bench.tile(table,SIZE,w.tiles,SIZE);if(r<0)throw new IOException("Tiles: "+Bench.error(r));}
       int r=Bench.check(table,SIZE,w.tiles,w.tiles==0?0:SIZE,work,bytes,Mapped.LINE,how,how==TODAY&&chunk==0?Bench.WIDEST:chunk,7);
       ok=r==0;if(!ok)k.put("way "+w,"refused: "+Bench.error(r));k.beat();
       return ok?w:null;
    }finally{if(work!=0)PackedLut.drop(work);if(!ok)w.close();}
 }
 /** Rows of the photo or piece at from, to another place or the same. Both as addresses for Bench. */
 void rows(long from,int fromBytes,int row,int count,long to,int toBytes,int out,int outStep,int pattern)throws IOException{
    long r=Bench.look(from,fromBytes,row*Mapped.STEP,Mapped.STEP,to,toBytes,out,outStep,Mapped.LINE,count,tiles!=0?tiles:table,SIZE,pattern,how,chunk);
    if(r<0)throw new IOException("Way "+this+": "+Bench.error(r));
 }
 void close(){if(tiles!=0)PackedLut.drop(tiles);tiles=0;}
 public String toString(){return how+"/"+chunk;}

 // The fastest one, UPROBE/BESTnnn.TXT. Every run of D4 writes a new file, and the last one counts.
 static void best(Kit k,PhotoWay w)throws IOException{
    for(int n=1;n<1000;n++){
       File f=file(k,n);if(!f.createNewFile())continue;
       FileOutputStream o=new FileOutputStream(f);try{o.write((w==null?"today":w.toString()).getBytes("US-ASCII"));o.getFD().sync();}finally{o.close();}
       return;
    }
 }
 private static File file(Kit k,int n){return new File(k.folder,String.format(java.util.Locale.US,"BEST%03d.TXT",n));}
 /** What D4 found, checked again with this table. Null: nothing is faster, or D4 never ran. */
 static PhotoWay best(Kit k,long table)throws IOException{
    int n=1;while(file(k,n).exists())n++;
    if(n==1){
       // Without D4, what the B tests found in normal memory.
       java.util.List<Way> l=Way.best(k.journal.read(),"B7","B6","B5");
       if(l.isEmpty()||l.get(0).score>=1000){k.put("best","none, D4 has no result");return null;}
       Way b=l.get(0);k.put("best",b.how+"/"+b.chunk+" from the B tests");return open(k,b.how,b.chunk,table);
    }
    BufferedReader r=new BufferedReader(new FileReader(file(k,n-1)),64);String s;try{s=r.readLine();}finally{r.close();}
    k.put("best",s);if(s==null||!s.matches("[0-9]{1,2}/[0-9]{1,5}"))return null;
    int i=s.indexOf('/');return open(k,Integer.parseInt(s.substring(0,i)),Integer.parseInt(s.substring(i+1)),table);
 }
}
