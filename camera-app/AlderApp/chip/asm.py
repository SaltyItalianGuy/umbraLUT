# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""A very small assembler for the plain core of the image chip."""
import struct
class Code:
    def __init__(s):s.b=[];s.names={};s.jumps=[];s.wants=[];s.later=[]
    def at(s):return 2*len(s.b)
    def name(s,n):assert n not in s.names;s.names[n]=s.at()
    def w(s,v):assert 0<=v<65536,hex(v);s.b.append(v)
    def two(s,op,d,a):s.w(op<<8|a<<4|d)
    def byte(s,op,d,v):assert -128<=v<128;s.w(op<<12|(v&255)<<4|d)
    # Memory
    def load(s,d,a,at=0):assert 0<=at<64 and at%4==0;s.w(6<<12|at//4<<8|a<<4|d)
    def store(s,v,a,at=0):assert 0<=at<64 and at%4==0;s.w(7<<12|at//4<<8|v<<4|a)
    def next(s,d,a):s.two(0x0c,d,a)
    def load8(s,d,a):s.two(0x04,d,a)
    def store8(s,v,a):s.two(0x0d,a,v)
    def store16(s,v,a):s.two(0x11,a,v)
    # Numbers
    def set(s,d,v):s.byte(9,d,v)
    def add(s,d,v):s.byte(10,d,v)
    def move(s,d,a):s.two(0x1b,d,a)
    def plus(s,d,a):s.two(0x1e,d,a)
    def minus(s,d,a):s.two(0x20,d,a)
    def both(s,d,a):s.two(0x23,d,a)
    def either(s,d,a):s.two(0x24,d,a)
    def shift(s,d,n):s.w((0x78 if n>0 else 0x79)<<9|abs(n)<<4|d)
    def big(s,d,v):s.wants.append((s.at(),d,v if isinstance(v,str) else v&0xffffffff));s.w(5<<12|d)
    def here(s,d):s.w(0x003<<4|d)
    # Questions: the answer goes into the flag
    def same(s,a,v):s.byte(8,a,v)
    def equal(s,a,b):s.two(0x2e,a,b)
    def above(s,a,b):s.two(0x31,a,b)
    def apart(s,a,b):s.two(0x33,a,b)
    # Jumps
    def go(s,n,op=11):s.jumps.append((s.at(),n));s.w(op<<12)
    def yes(s,n):s.go(n,12)
    def no(s,n):s.go(n,13)
    def to(s,r):s.w(0x00a<<4|r)
    def call(s,r):s.w(0x00b<<4|r)
    def back(s):s.w(3)
    def sleep(s):s.w(0);s.w(4);s.w(0)
    def even(s):
        while s.at()%4:s.w(0)
    def pool(s):
        """The big numbers used since the last pool. Put it where the program never runs into it."""
        s.even();have={}
        for p,d,v in s.wants:
            if v not in have:
                have[v]=s.at()
                if isinstance(v,str):s.later.append((s.at(),v));s.w(0);s.w(0)
                else:s.w(v&65535);s.w(v>>16)
            k=(have[v]-(p&~3)-4)//4;assert 0<=k<256;s.b[p//2]=5<<12|k<<4|d
        s.wants=[]
    def bytes(s):
        assert not s.wants
        for p,n in s.jumps:
            k=(s.names[n]-p-4)//2;assert -2048<=k<2048;s.b[p//2]|=k&4095
        for p,n in s.later:s.b[p//2]=s.names[n]
        s.jumps=[];s.later=[];return struct.pack('<%dH'%len(s.b),*s.b)
