// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
import java.io.*;
import java.util.*;

/** The front part of a RAW file for a photo whose sensor data this app writes itself. The frame comes from an older RAW of the same
    camera. Everything that belongs to the photo comes from its own JPEG: white balance, exposure, date, Sony's own notes, both
    small pictures. Checked against pairs that the camera wrote itself. */
final class Header {
 /** The front of the file, up to the sensor's data. */
 byte[] front;
 /** The preview, when it does not fit in the front. It then goes behind the sensor's data, where the front expects it. */
 byte[] tail=new byte[0];int more;
 /** Kept from one RAW to the next. New ones for every RAW, about 1 MB each time, made Java clean up its memory, and all of 0.79's
     late button moments of 40 to 241 ms came while a RAW was finished. */
 static final class Room{byte[] front,head=new byte[131072],view=new byte[600000];}
 /** Red, green and blue, 1024 for green. layers: how often Sony enciphered its notes. */
 int[] balance;int layers;String note="";
 /** Notes about the exposure, for a file of another form: tag, type, count, and the bytes. */
 final TreeMap<Integer,Object[]> main=new TreeMap<Integer,Object[]>(),exposure=new TreeMap<Integer,Object[]>();
 private static void take(TreeMap<Integer,Object[]> to,byte[] b,TreeMap<Integer,Tag> from,int... keys){for(int k:keys){Tag t=from.get(k);if(t!=null&&t.size<256&&t.at+t.size<=b.length)to.put(k,new Object[]{t.type,t.count,Arrays.copyOfRange(b,t.at,t.at+t.size)});}}
 private static final int[] CIPHERED={0x2010,0x9050,0x9400,0x9401,0x9404,0x9405,0x9406,0x9407,0x9408,0x9409,0x940e,0x940f};
 /** Sizes of the picture. They are those of the small JPEG in RAW-LUT, and the pattern has the RAW's own already. */
 private static boolean size(int k){return k==0xa002||k==0xa003||k==0xb02b;}
 private static final int[] PLAIN=new int[256];
 static{for(int i=0;i<256;i++)PLAIN[i]=i;for(int i=0;i<249;i++)PLAIN[i*i*i%249]=i;}
 private static final class Tag{int type,count,at,size;}

 /** end: where the sensor's data ends in the finished file. */
 static Header build(byte[] pattern,File jpeg,long end)throws IOException{return build(pattern,jpeg,end,new Room());}
 static Header build(byte[] pattern,File jpeg,long end,Room room)throws IOException{
    if(room.front==null||room.front.length!=pattern.length)room.front=new byte[pattern.length];
    System.arraycopy(pattern,0,room.front,0,pattern.length);Header h=new Header();byte[] a=h.front=room.front;
    RandomAccessFile in=new RandomAccessFile(jpeg,"r");
    try{
       byte[] b=in.length()<room.head.length?new byte[(int)in.length()]:room.head;in.readFully(b);
       int t=tiff(b);
       TreeMap<Integer,Tag> a0=dir(a,le(a,4),0),b0=dir(b,t+le(b,t+4),t),ae=dir(a,le(a,need(a0,0x8769).at),0),be=dir(b,t+le(b,need(b0,0x8769).at),t);
       TreeMap<Integer,Tag> am=maker(a,need(ae,0x927c),0),bm=maker(b,need(be,0x927c),t);
       int copied=0;take(h.main,b,b0,0x10f,0x110,0x112,0x132);take(h.exposure,b,be,0x829a,0x829d,0x8822,0x8827,0x9000,0x9003,0x9204,0x9207,0x920a,0xa405,0xa434);
       for(int k:new int[]{0x112,0x132})copied+=same(a,a0.get(k),b,b0.get(k),0);
       for(Map.Entry<Integer,Tag> e:be.entrySet()){int k=e.getKey();if(k!=0x927c&&k!=0xa005&&k!=0x9102&&!size(k))copied+=same(a,ae.get(k),b,e.getValue(),0);}
       // Every save of one session enciphers these notes once more. A reader expects them enciphered once.
      // Eight times is the same as not at all, so the 8th, 16th and 24th save look like plain notes.
       Tag w=need(bm,0x9408);byte[] x=null;
       for(int n=1;n<=8;n++){x=peel(b,w,n);if(le2(x,0x2b8)==1024){h.layers=n;break;}x=null;}
       if(x==null)throw new IOException("Unknown white balance note");
       h.balance=new int[]{le2(x,0x2b6),1024,le2(x,0x2ba)};
       for(int v:h.balance)if(v<256||v>8192)throw new IOException("White balance "+Arrays.toString(h.balance));
       for(Map.Entry<Integer,Tag> e:bm.entrySet()){
          int k=e.getKey();if(k==0x2001||size(k))continue;
          copied+=same(a,am.get(k),b,e.getValue(),Arrays.binarySearch(CIPHERED,k)>=0?h.layers-1:0);
       }
       h.white(a0);
       h.small(b0,b,t,Arrays.asList(a0,ae,am));
       Tag p=need(bm,0x2001);if(p.size<1000||p.size>2000000)throw new IOException("Preview bytes="+p.size);
       int n=p.size-32;if(room.view.length<n)room.view=new byte[Math.max(n,600000)];byte[] v=room.view;in.seek(p.at+32);in.readFully(v,0,n);
       // Sony blanks the first byte in the JPEG's copy.
       if(v[0]!=0&&(v[0]&255)!=0xff||(v[1]&255)!=0xd8)throw new IOException("No preview");v[0]=(byte)0xff;
       int from=need(a0,0x201).at,size=need(a0,0x202).at,place=le(a,from);
       if(n<=a.length-place){Arrays.fill(a,place,a.length,(byte)0);System.arraycopy(v,0,a,place,n);}
       else{h.tail=v;h.more=n;put(a,from,(int)end);Arrays.fill(a,place,a.length,(byte)0);}
       put(a,size,n);
       h.note="notes copied="+copied+" enciphered="+h.layers+" times, white balance "+h.balance[0]+" 1024 "+h.balance[2]+" preview="+n+(h.more>0?" behind the data":" in front");
       return h;
    }catch(IndexOutOfBoundsException e){throw new IOException("Unexpected JPEG notes");}
    finally{in.close();}
 }
 /** The white balance a raw editor starts with. It stands in a block that Sony enciphers with a key next to it. */
 private void white(TreeMap<Integer,Tag> a0)throws IOException{
    TreeMap<Integer,Tag> p=dir(front,le(front,need(a0,0xc634).at),0);
    int at=le(front,need(p,0x7200).at),n=le(front,need(p,0x7201).at),key=le(front,need(p,0x7221).at);
    mask(front,at,n,key);
    try{Tag w=need(dir(front,at,0),0x7313);if(w.count!=4||w.size!=8)throw new IOException("White balance tag");
       int[] v={balance[0],balance[1],balance[1],balance[2]};for(int i=0;i<4;i++){front[w.at+2*i]=(byte)v[i];front[w.at+2*i+1]=(byte)(v[i]>>8);}
    }finally{mask(front,at,n,key);}
 }
 /** The smallest picture. When it does not fit, there is none, rather than one of another photo. */
 private void small(TreeMap<Integer,Tag> b0,byte[] b,int t,List<TreeMap<Integer,Tag>> all)throws IOException{
    int next=le(front,le(front,4)+2+12*le2(front,le(front,4)));if(next==0)return;
    TreeMap<Integer,Tag> a1=dir(front,next,0);Tag o=a1.get(0x201),s=a1.get(0x202);if(o==null||s==null)return;
    int i=t+le(b,t+4),m=le(b,i+2+12*le2(b,i)),place=le(front,o.at),old=le(front,s.at),n=0,from=0;
    if(m!=0){TreeMap<Integer,Tag> b1=dir(b,t+m,t);if(b1.get(0x201)!=null&&b1.get(0x202)!=null){from=t+le(b,b1.get(0x201).at);n=le(b,b1.get(0x202).at);}}
    // As far as the next thing in the file.
    int slot=front.length;for(TreeMap<Integer,Tag> d:all)for(Tag x:d.values())if(x.at>=place+old)slot=Math.min(slot,x.at);
    for(int k:new int[]{0x8769,0x14a,0xc634})if(all.get(0).get(k)!=null){int v=le(front,all.get(0).get(k).at);if(v>=place+old)slot=Math.min(slot,v);}
    slot-=place;
    Arrays.fill(front,place,place+old,(byte)0);
    if(n>0&&n<=slot&&from+n<=b.length){System.arraycopy(b,from,front,place,n);put(front,s.at,n);}else put(front,s.at,0);
 }
 private static int same(byte[] a,Tag x,byte[] b,Tag y,int layers){
    if(x==null||y==null||x.type!=y.type||x.count!=y.count)return 0;
    System.arraycopy(b,y.at,a,x.at,x.size);for(;layers>0;layers--)for(int i=x.at;i<x.at+x.size;i++)a[i]=(byte)PLAIN[a[i]&255];return 1;
 }
 private static byte[] peel(byte[] b,Tag t,int n){
    byte[] r=Arrays.copyOfRange(b,t.at,t.at+t.size);if(t.at+t.size>b.length)throw new IndexOutOfBoundsException();
    for(;n>0;n--)for(int i=0;i<r.length;i++)r[i]=(byte)PLAIN[r[i]&255];return r;
 }
 private static int tiff(byte[] b)throws IOException{
    int o=2;while((b[o]&255)==0xff&&(b[o+1]&255)!=0xe1)o+=2+((b[o+2]&255)<<8|b[o+3]&255);
    if((b[o]&255)!=0xff||b[o+4]!='E'||b[o+5]!='x'||le2(b,o+10)!=0x4949)throw new IOException("No notes in the JPEG");
    return o+10;
 }
 private static TreeMap<Integer,Tag> maker(byte[] b,Tag m,int base)throws IOException{return dir(b,m.at+(b[m.at]=='S'&&b[m.at+1]=='O'?12:0),base);}
 private static TreeMap<Integer,Tag> dir(byte[] b,int at,int base)throws IOException{
    TreeMap<Integer,Tag> r=new TreeMap<Integer,Tag>();int n=le2(b,at);if(n<1||n>300)throw new IOException("Tag list of "+n);
    int[] size={0,1,1,2,4,8,1,1,2,4,8,4,8,4};
    for(int i=0;i<n;i++){
       int p=at+2+12*i;Tag t=new Tag();t.type=le2(b,p+2);t.count=le(b,p+4);
       if(t.type<1||t.type>13||t.count<0||t.count>10000000)throw new IOException("Tag "+Integer.toHexString(le2(b,p)));
       t.size=size[t.type]*t.count;t.at=t.size<=4?p+8:base+le(b,p+8);r.put(le2(b,p),t);
    }
    return r;
 }
 private static Tag need(TreeMap<Integer,Tag> d,int k)throws IOException{Tag t=d.get(k);if(t==null)throw new IOException("Tag "+Integer.toHexString(k)+" missing");return t;}
 private static int le2(byte[] b,int p){return b[p]&255|(b[p+1]&255)<<8;}
 private static int le(byte[] b,int p){return le2(b,p)|le2(b,p+2)<<16;}
 private static void put(byte[] b,int p,int v){for(int i=0;i<4;i++)b[p+i]=(byte)(v>>>8*i);}
 /** Enciphers and deciphers, both are the same step. */
 private static void mask(byte[] b,int at,int n,int key){
    int[] pad=new int[128];
    for(int i=0;i<4;i++)pad[i]=key=key*48828125+1;
    pad[3]=pad[3]<<1|(pad[0]^pad[2])>>>31;
    for(int i=4;i<127;i++)pad[i]=(pad[i-4]^pad[i-2])<<1|(pad[i-3]^pad[i-1])>>>31;
    for(int i=0;i<127;i++)pad[i]=Integer.reverseBytes(pad[i]);
    for(int i=0,p=127;i<n/4;i++,p++){pad[p&127]=pad[p+1&127]^pad[p+65&127];put(b,at+4*i,le(b,at+4*i)^pad[p&127]);}
 }
}
