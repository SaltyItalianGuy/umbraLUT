# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""python neutral.py IN OUT   takes everything personal out of the front of a Sony a7 RAW (the first 462848 bytes of an ARW).
Both pictures become plain grey, the dates zero, and Sony's own notes about the photo and the camera (serial number, number of
photos taken) are emptied. The app fills them from the JPEG of every new photo. The structure and all sizes stay as they are."""
import io,struct,sys
from PIL import Image
SIZE={1:1,2:1,3:2,4:4,5:8,6:1,7:1,8:2,9:4,10:8}
def u(d,k,o):return struct.unpack_from('<'+k,d,o)[0]
def tags(d,o):
    r={};n=u(d,'H',o)
    for i in range(n):
        p=o+2+12*i;s=SIZE[u(d,'H',p+2)]*u(d,'I',p+4);r[u(d,'H',p)]=(p+8 if s<=4 else u(d,'I',p+8),s)
    return r,u(d,'I',o+2+12*n)
def pad(at,n,key):
    M=0xffffffff;p=[0]*128
    for i in range(4):key=(key*48828125+1)&M;p[i]=key
    p[3]=(p[3]<<1|(p[0]^p[2])>>31)&M
    for i in range(4,127):p[i]=((p[i-4]^p[i-2])<<1|(p[i-3]^p[i-1])>>31)&M
    p=[int.from_bytes(x.to_bytes(4,'big'),'little') for x in p];o=bytearray()
    for q in range(127,127+n//4):p[q&127]=p[(q+1)&127]^p[(q+65)&127];o+=struct.pack('<I',p[q&127])
    return bytes(o)
def picture(d,at,n):
    w,h=Image.open(io.BytesIO(bytes(d[at:at+n]))).size;o=io.BytesIO();Image.new('RGB',(w,h),(128,128,128)).save(o,'JPEG',quality=80,subsampling=1)
    b=o.getvalue();assert len(b)<=n;d[at:at+n]=b+bytes(n-len(b));print('picture',w,h,'at',at)
def main(src,to):
    d=bytearray(open(src,'rb').read());assert len(d)==462848
    first,then=tags(d,u(d,'I',4));exif,_=tags(d,u(d,'I',first[0x8769][0]));small,_=tags(d,then)
    a,n=exif[0x927c];notes,_=tags(d,a);private,_=tags(d,u(d,'I',first[0xc634][0]))
    for x,s in (first[0x132],exif[0x9003],exif[0x9004],small[0x132]):d[x:x+s]=b'0000:00:00 00:00:00\0'
    for k,(x,s) in notes.items():
        if s>4 and k not in(0xb020,0xb02b,0xb02c):d[x:x+s]=bytes(s)
    x,s=private[0x7250];d[x:x+s]=pad(x,s,u(d,'I',private[0x7221][0]))   # Sony's notes on how it developed that photo, now all zero
    for t in(first,small):picture(d,u(d,'I',t[0x201][0]),u(d,'I',t[0x202][0]))
    e=u(d,'I',first[0x201][0])+u(d,'I',first[0x202][0]);d[e:]=bytes(len(d)-e)
    open(to,'wb').write(d)
if __name__=='__main__':main(*sys.argv[1:3])
