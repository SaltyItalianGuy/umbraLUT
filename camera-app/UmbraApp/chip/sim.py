# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""A small model of the image chip's plain core and its copy unit, enough to run a copy program on the PC."""
import struct,sys
from dis import one
M=0xffffffff
def s32(v):return v-(1<<32) if v&0x80000000 else v
class Chip:
    def __init__(c,prog,mbx=(0,0,0,0),base=0,at=0x01000000,verbose=False):
        c.L=bytearray(0x20000);c.D={};c.io={};c.log=[];c.base=base;c.v=verbose;c.dma=[];c.r=[0xdead0000+i for i in range(16)];c.lr=0;c.f=0;c.n=0
        c.ram=bytearray(0x6000000);c.ram[at:at+len(prog)]=prog;c.pc=(0x80000000|at)+0x200
        for i,m in enumerate(mbx):c.io[0x481c0+4*i]=m
        c.io[0x49c80]=base;c.io[0x49804]=0;c.touched=set();c.done=False
    def where(c,a):
        if a<0x20000:return c.L,a
        if a>>30==2:
            a&=0x1fffffff
            if a<len(c.ram):return c.ram,a
        raise Exception('address %08x pc %x'%(a,c.pc))
    def rd(c,a,n):
        if 0x40000<=a<0x50000:
            v=c.io.get(a&~3,0)>>(8*(a&3))&((1<<8*n)-1);c.log.append(('R',a,v,c.pc));return v
        if a%n:raise Exception('unaligned read %x'%a)
        m,o=c.where(a);return int.from_bytes(m[o:o+n],'little')
    def wr(c,a,v,n):
        v&=(1<<8*n)-1
        if 0x40000<=a<0x50000:
            c.io[a]=v;c.log.append(('W',a,v,c.pc))
            if a==0x48208 and v&0x10000:c.start()
            return
        if a%n:raise Exception('unaligned write %x'%a)
        m,o=c.where(a);m[o:o+n]=v.to_bytes(n,'little')
    def start(c):
        p=c.io.get(0x48234,0);k=0
        while k<8:
            w=struct.unpack_from('<4I',c.L,p);c.log.append(('D',p,w,c.pc))
            if w[0]==1 and w[1]==0x40000000:break
            ext=w[0];loc=(w[1]&0xffff)<<2 if w[1]>>31 else (w[1]&0x7ffff)<<2;n=(w[2]>>16)+1
            if w[2]&0x4000:ext=(ext+c.io.get(0x48238,0))&M
            e=ext&0x1fffffff
            c.dma.append((ext,w[1],w[2],w[3]))
            if ext>>28==5 or w[3]:pass
            elif w[1]>>30==0:
                if e+n<=len(c.ram):c.L[loc:loc+n]=c.ram[e:e+n]
            else:c.ram[e:e+n]=c.L[loc:loc+n]
            p+=16;k+=1
    def step(c):
        a=c.pc;m,o=c.where(a);i=int.from_bytes(m[o:o+2],'little');c.n+=1;c.pc=a+2
        d,s,n=i&15,i>>4&15,i>>8&15;i8=i>>4&255;x8=i8-256 if i8&128 else i8;r=c.r;h=i>>8;q=i>>12
        sx=lambda v,b:(v-(1<<b) if v>>(b-1)&1 else v)&M
        if i==0:return
        if i==1:c.f=0;return
        if i==2:c.f=1;return
        if i==3:c.pc=c.lr;return
        if i==4:
            c.log.append(('I',0,0,a));c.idle=getattr(c,'idle',0)+1;return
        t=i>>4
        if t==2:r[d]=c.f
        elif t==3:r[d]=a+4
        elif t==5:f=r[d]>>31;r[d]=(r[d]<<1|c.f)&M;c.f=f
        elif t==6:f=r[d]&1;r[d]=r[d]>>1|c.f<<31;c.f=f
        elif t==7:c.f=r[d]>>31;r[d]=r[d]<<1&M
        elif t==8:c.f=r[d]&1;r[d]=s32(r[d])>>1&M
        elif t==9:c.f=int(s32(r[d])>0)
        elif t==10:c.pc=r[d]
        elif t==11:c.lr=a+2;c.pc=r[d]
        elif t==12:c.lr=c.rd(r[d],4);r[d]=(r[d]+4)&M
        elif t==13:r[d]=(r[d]-4)&M;c.wr(r[d],c.lr,4)
        elif 1<=h<=0xc:
            k=(h-1)%3;z=(h-1)//3;sz=(1,1,2,4)[z];ad=(r[s]+(r[0] if k==1 else 0))&M;v=c.rd(ad,sz)
            if k==2:r[s]=(r[s]+sz)&M
            r[d]=sx(v,8*sz) if z in(0,2) else v
        elif 0xd<=h<=0x18:
            k=(h-0xd)%4;sz=(1,2,4)[(h-0xd)//4]
            if k==3:r[d]=(r[d]-sz)&M
            v=r[s];c.wr((r[d]+(r[0] if k==1 else 0))&M,v,sz)
            if k==2:r[d]=(r[d]+sz)&M
        elif 0x19<=h<=0x33:
            A,B=r[d],r[s]
            if h==0x19:r[d]=sx(B&255,8)
            elif h==0x1a:r[d]=sx(B&65535,16)
            elif h==0x1b:r[d]=B
            elif h==0x1c:r[d]=B&255
            elif h==0x1d:r[d]=B&65535
            elif h==0x1e:r[d]=(A+B)&M
            elif h==0x20:r[d]=(A-B)&M
            elif h==0x22:r[d]=A*B&M
            elif h==0x23:r[d]=A&B
            elif h==0x24:r[d]=A|B
            elif h==0x25:r[d]=~B&M
            elif h==0x26:r[d]=A^B
            elif h==0x27:r[d]=-B&M
            elif h==0x29:r[d]=A<<(B&31)&M
            elif h==0x2a:r[d]=A>>(B&31)
            elif h==0x2e:c.f=int(A==B)
            elif h==0x2f:c.f=int(A>=B)
            elif h==0x30:c.f=int(s32(A)>=s32(B))
            elif h==0x31:c.f=int(A>B)
            elif h==0x32:c.f=int(s32(A)>s32(B))
            elif h==0x33:c.f=int(A&B==0)
            else:raise Exception('op %04x at %x'%(i,a))
        elif q==4:r[d]=sx(c.rd(a+4+i8*2,2),16)
        elif q==5:r[d]=c.rd((a&~3)+4+i8*4,4)
        elif q==6:r[d]=c.rd((r[s]+n*4)&M,4)
        elif q==7:c.wr((r[d]+n*4)&M,r[s],4)
        elif q==8:c.f=int(r[d]==x8&M)
        elif q==9:r[d]=x8&M
        elif q==10:r[d]=(r[d]+x8)&M
        elif q in(11,12,13):
            j=i&4095;j=j-4096 if j&2048 else j
            if q==11 or q==12 and c.f or q==13 and not c.f:
                c.pc=a+4+2*j
        elif i>>9==0x78:r[d]=r[d]<<(i>>4&31)&M
        elif i>>9==0x79:r[d]=r[d]>>(i>>4&31)
        elif i>>9==0x7a:r[d]=s32(r[d])>>(i>>4&31)&M
        else:raise Exception('op %04x at %x'%(i,a))
    def run(c,limit=30000000):
        last=None
        while c.n<limit:
            a=c.pc;c.step()
            # sleeping for ever: a branch back to the same sleep
            if c.pc==a-6 or c.pc==a-4 and False:pass
            if c.log and c.log[-1][0]=='I':
                if last==(c.log[-1][3],len(c.log)-1):pass
                if len(c.log)>3 and all(x[0]=='I' for x in c.log[-3:]) and c.log[-1][3]==c.log[-3][3]:c.done=True;return c
        raise Exception('did not finish, pc %x'%c.pc)
def job(prog,w=64,rows=3,sa=64,sb=80,mode=0,base=0,status=0x300100,param=0x300000,src=0x400000,dst=0x500000,mbx1=0):
    c=Chip(prog,(param+base,mbx1,0,0),base)
    import random;R=random.Random(1);n=0x40000
    c.ram[src:src+n]=bytes(R.randrange(256) for _ in range(n));c.ram[status]=255
    struct.pack_into('<8I',c.ram,param,src+base,dst+base,w,rows,mode,sa,sb,status+base)
    return c
if __name__=='__main__':
    b=open(sys.argv[1],'rb').read();c=job(b)
    try:c.run()
    except Exception as e:print('STOP',e)
    for x in c.log:
        k,a,v,p=x
        if p>>31:p='boot+%x'%((p&0xffffff)-0x270)
        else:p='text+%x'%p
        print({'R':'read  %05x = %x','W':'write %05x = %x','I':'sleep %s%s','D':'copy list at %x: %s'}[k]%((a,v) if k!='D' else (a,' '.join('%08x'%y for y in v))) if k!='I' else 'sleep',' @',p)
    print('instructions',c.n,'status',c.ram[0x300100:0x300140].hex())
    ok=all(c.ram[0x500000+160*i:0x500000+160*i+128]==c.ram[0x400000+128*i:0x400000+128*i+128] for i in range(3));print('copied',ok)
