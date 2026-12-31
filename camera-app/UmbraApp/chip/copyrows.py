# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""Makes the program that copies rows. See README.md for what it does and what the addresses mean."""
import struct,sys
from asm import Code
READ,WRITE=0x3ff80000,0x80000000
LIST,ROOM,WINDOWS=0x1fc0,0x2800,0x1800

def copier():
    """Runs in the chip's own memory from 0."""
    c=Code();src,dst,left,stepA,stepB,row,lst,ctl,one,state,clear,look=8,9,10,11,12,13,7,14,6,5,4,3
    c.big(0,0x481c0);c.load(4,0);c.big(look,'find');c.call(look);c.move(13,0)       # 13: the app's block
    c.big(1,0x48190);c.store(13,1);c.load(2,13);c.store(2,1,4);c.big(2,0x54c091);c.store(2,1,12)
    c.big(0,0x481c0);c.load(0,0);c.store(0,1,8)
    c.load(4,13,0);c.call(look);c.move(src,0)
    c.load(4,13,4);c.call(look);c.move(dst,0)
    c.load(4,13,28);c.call(look);c.move(state,0);c.big(15,LIST)
    c.load(1,13,8);c.shift(1,1);c.load(left,13,12)
    c.load(stepA,13,20);c.shift(stepA,1);c.load(stepB,13,24);c.shift(stepB,1);c.move(row,1)
    # Only whole groups of 8 bytes, and not more than the copy unit can take at once.
    c.move(0,src);c.either(0,dst);c.either(0,row);c.either(0,stepA);c.either(0,stepB);c.set(1,7);c.apart(0,1);c.no('bad')
    c.same(row,0);c.yes('bad');c.big(1,16384);c.above(row,1);c.yes('bad');c.same(left,0);c.yes('good')
    c.big(lst,LIST);c.big(ctl,0x48200);c.set(one,1);c.big(clear,0xfffeffff)
    # The end of the list, the length, and the inside address for writing stay the same.
    c.store(one,lst,16);c.set(0,1);c.shift(0,30);c.store(0,lst,20);c.set(0,0);c.store(0,lst,24);c.store(0,lst,28);c.store(0,lst,12)
    c.move(0,row);c.add(0,-1);c.shift(0,16);c.store(0,lst,8)
    c.add(row,-8);c.shift(row,16);c.big(0,WRITE|ROOM//4);c.either(row,0)
    c.go('row');c.pool()
    c.name('row')
    for outside,step,inside in((src,stepA,None),(dst,stepB,row)):
        c.move(0,outside);c.shift(0,-30);c.same(0,1);c.move(0,outside);c.big(1,0x3fffffff)
        n='far%d'%outside;c.no(n);c.big(1,0x5fffffff);c.name(n);c.both(0,1);c.store(0,lst)
        if inside is None:c.big(0,READ|ROOM//4);c.store(0,lst,4)
        else:c.store(inside,lst,4)
        c.big(0,0x10000);c.store(lst,ctl,0x34);c.store(one,ctl,0x30);c.store(0,ctl,8);c.sleep();c.store(clear,ctl);c.plus(outside,step)
    c.add(left,-1);c.same(left,0);c.no('row')
    c.name('good');c.set(0,0);c.go('tell')
    c.name('bad');c.set(0,1)
    c.name('tell');c.store8(0,state);c.set(0,0x55);c.add(state,1);c.store8(0,state)
    # Done. First the written bytes have to leave the cache.
    c.big(8,0x48000);c.set(9,1);c.big(0,0x48174);c.load(0,0);c.same(0,0);c.no('more');c.big(0,0x49c00);c.load(0,0);c.same(0,0);c.yes('push')
    c.name('more');c.add(9,32)
    c.name('push');c.set(10,0);c.store(10,8,0x30);c.big(3,0x48170);c.big(2,0x48100);c.load(2,2);c.big(0,0xbfffffff);c.both(2,0);c.set(4,64);c.big(5,0x80);c.go('ask')
    c.name('read');c.same(4,0);c.yes('wait');c.load(0,2);c.plus(2,5);c.add(4,-1)
    c.name('ask');c.load8(0,3);c.same(0,0);c.no('read')
    c.name('wait');c.big(1,0x49804);c.name('busy');c.load(0,1);c.same(0,0);c.no('busy')
    c.set(1,2);c.store(10,8,0x20);c.store(1,8,0x24);c.store(10,8,0);c.store(1,8,4);c.big(2,0x48208);c.store(10,2)
    c.store(9,8,0x30);c.big(2,0x48258);c.store(9,2)
    c.name('end');c.sleep();c.go('end');c.pool()
    # From an address of the app in 4 to one of the chip in 0. Uses 0 to 2, 5 and 6.
    c.name('find');c.big(1,0x49e00);c.set(2,22);c.set(5,-128);c.both(5,4)
    c.name('window');c.load(0,1);c.same(0,0);c.yes('skip')
    c.load(6,1,12);c.above(6,5);c.yes('skip')                       # 6: where the window begins, seen by the app
    c.load(0,1,8);c.plus(0,6);c.load(12,1,4);c.minus(0,12);c.above(5,0);c.yes('skip')
    c.set(0,1);c.shift(0,30);c.plus(0,4);c.plus(0,12);c.minus(0,6);c.back()
    c.name('skip');c.add(1,16);c.add(2,-1);c.same(2,0);c.no('window')
    c.move(1,4);c.shift(1,-31);c.same(1,0);c.no('none')
    c.big(1,0x50000000);c.both(1,4);c.big(2,0x40000000);c.equal(1,2);c.no('plain')
    c.move(0,4);c.shift(0,-1);c.big(1,0x30000000);c.both(0,1);c.big(1,0x0fffffff);c.both(1,4);c.either(0,1);c.go('seen')
    c.name('plain');c.big(1,0x49c80);c.load(1,1);c.move(0,4);c.minus(0,1);c.move(1,0);c.shift(1,-29);c.same(1,0);c.no('none')
    c.name('seen');c.big(1,0x80000000);c.either(0,1);c.back()
    c.name('none');c.set(0,-1);c.back();c.pool()
    while c.at()%16:c.w(0)
    return c.bytes()

def start(size):
    """Runs first, from the camera's memory. Fetches the copier into the chip's own memory and goes there."""
    c=Code();base,a,b=13,8,9
    c.here(base);c.go('begin')                                       # base: this block + 4
    words=[0x13442,0x100a0005,0,0,0,0,0,0,0,0x17800,0x682]           # What such a block says about itself. Sizes follow below.
    for v in words:c.w(v&65535);c.w(v>>16)
    c.name('begin');c.add(base,-4)
    c.big(a,0x48000);c.big(b,0x48200);c.big(2,0x103)
    c.load(0,a,4);c.load(1,a,0x24);c.either(0,2);c.store(0,a,4);c.either(1,2);c.store(1,a,0x24)
    c.set(1,-1);c.move(0,a);c.add(0,8);c.store16(1,0);c.set(5,0);c.big(0,0x48240);c.store(5,0)
    c.big(10,LIST);c.move(3,10);c.set(4,1);c.set(6,1);c.shift(6,30);c.big(7,0x481c4);c.load(7,7);c.same(7,0);c.yes('fetch')
    c.big(1,0x49d00);c.store(5,1,0x30);c.store(7,1,0x3c);c.set(0,-1);c.store(0,1,0x38);c.big(0,0x5ffffe00);c.store(0,1,0x34);c.store(4,1,0x30)
    c.store(0,3);c.big(0,READ|WINDOWS//4);c.store(0,3,4);c.big(0,(352-1)<<16);c.store(0,3,8);c.store(5,3,12);c.add(3,16)
    c.name('fetch');c.move(0,base);c.big(1,'copier');c.plus(0,1)
    c.move(2,0);c.shift(2,-30);c.same(2,1);c.big(1,0x3fffffff);c.no('near');c.big(1,0x5fffffff);c.name('near');c.both(0,1)
    c.store(0,3);c.big(0,READ);c.store(0,3,4);c.big(0,(size-1)<<16);c.store(0,3,8);c.store(5,3,12)
    c.store(4,3,16);c.store(6,3,20);c.store(5,3,24);c.store(5,3,28)
    c.store(5,b,0x38);c.load(0,a,0x20);c.store(0,a,0x20);c.load(0,a);c.store(0,a)
    c.store(10,b,0x34);c.store(4,b,0x30);c.big(0,0x10000);c.store(0,b,8);c.sleep();c.big(0,0xfffeffff);c.store(0,b)
    c.same(7,0);c.yes('run');c.big(1,WINDOWS);c.big(2,0x49e00);c.set(3,22)
    c.name('copy');c.next(0,1);c.store(5,2)
    for k in(4,8,12):c.next(7,1);c.store(7,2,k)
    c.store(0,2);c.add(2,16);c.add(3,-1);c.same(3,0);c.no('copy')
    c.name('run');c.store(5,b,0x34);c.store(5,b,8);c.big(0,0x4825c);c.store(4,0);c.to(5)
    while (c.at()+4*len({v for _,_,v in c.wants}))%16:c.w(0)
    # The copier follows the numbers.
    n=c.at()+4*len({v for _,_,v in c.wants});c.names['copier']=n;c.pool();assert c.at()==n,(c.at(),n)
    return bytearray(c.bytes()),n

def build():
    text=copier();block,n=start(len(text));end=n+len(text)
    for at,v in((3,end),(4,n),(5,end),(6,end)):struct.pack_into('<I',block,4*at,v)
    head=bytearray(512);name=b'UMBRACOPY1.0'
    struct.pack_into('<5I',head,0,0x91130aaa,0x02000004,0x01000000,0x1000c,0);head[0x14:0x20]=name
    struct.pack_into('<5I',head,0x20,0x0600000c,1,1,0x50,512);head[0x34:0x40]=name
    # 64 switches, and one start address for each of the 54 signals the chip can get. This program uses none of them.
    head[0x70]=1;head[0x80:0xc0]=b'\1'*64
    for k in(3,23,27,31,35,39,43,47,62,63):head[0x80+k]=0
    struct.pack_into('<54I',head,0xc0,*[0x76]*54);head[0x198:0x1a0]=b'\xff'*8
    f=bytes(head)+bytes(block)+text;f+=b'\0'*(-len(f)%256)
    return f+struct.pack('<I',sum(struct.unpack('<%dI'%(len(f)//4),f))&0xffffffff)
if __name__=='__main__':
    f=build();open(sys.argv[1],'wb').write(f);print(sys.argv[1],len(f),'bytes')
