// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package com.sony.scalar.hardware;
/** The three 48 MB areas of the Light Graffiti layout, and its pool of 3 MB pieces (CAMERA-BEHAVIOUR.md, section 2).
    Each area is divided in one way at a time. Small pieces take an area first, and the pool only after that. */
public class Areas {
 static final int MB=1048576;static final int[] KINDS={3,6,12,24,48};
 private final int[] kind=new int[3],used=new int[3];private int pool;
 /** A place for this many bytes, or -1. */
 public synchronized int take(int bytes){
    int a=find(bytes);
    if(a>=0&&saves>0&&free()==0)android.util.Log.e("MOCK","FATAL the last free area is taken during a save, bytes="+bytes);
    return a;
 }
 private int saves;
 synchronized void saving(boolean on){saves+=on?1:-1;}
 private int find(int bytes){
    int k=0;for(int x:KINDS)if(bytes<=x*MB){k=x;break;}
    if(k==0&&bytes<=50331648)k=48;if(k==0)return -1;
    int n=48/k;
    for(int a=0;a<3;a++)if(kind[a]==k)for(int s=0;s<n;s++)if((used[a]>>s&1)==0){used[a]|=1<<s;return a*16+s;}
    for(int a=0;a<3;a++)if(kind[a]==0){kind[a]=k;used[a]=1;return a*16;}
    if(k==3)for(int s=0;s<16;s++)if((pool>>s&1)==0){pool|=1<<s;return 48+s;}
    return -1;
 }
 public synchronized void give(int place){
    if(place<0)return;
    if(place>=48){pool&=~(1<<place-48);return;}
    int a=place/16;used[a]&=~(1<<place%16);if(used[a]==0)kind[a]=0;
 }
 /** Nothing is taken, not even a small piece. */
 synchronized boolean empty(){return free()==3&&pool==0;}
 public synchronized int free(){int n=0;for(int k:kind)if(k==0)n++;return n;}
}
