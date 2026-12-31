# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""Makes the table that divides the image memory of the Sony a7 (8 Gb, 24 megapixels). Only numbers, no program.

Every record starts with 20 numbers: 0, 0, the area it divides, its own number, zeros, and a mark. Then come the parts, five numbers
each: 0, kind, number, bytes, 0x10f, and an end. An area is always divided in one of its ways at a time."""
import struct,sys
MB=1<<20
PHOTO,BUFFER,RAW=9,7,13                      # Kinds: a finished photo, a buffer, an undeveloped photo
# The whole memory.
TOP=[(RAW,0x337,24),(PHOTO,0x338,48),(PHOTO,0x339,48),(PHOTO,0x33a,48),(BUFFER,0x33b,24),(RAW,0x33c,24),(BUFFER,0x33d,48)]
def equal(*sizes):return [[(BUFFER,n,48//k)]*k for n,k in sizes]
THIRDS=[[(PHOTO,0x229,48)]]+equal((0x310,1),(0x311,2),(0x312,4),(0x313,8),(0x319,16))
# The ways to divide each area, in the order in which the camera tries them.
WAYS=[(0x337,[[(RAW,0xec,24)],[(BUFFER,0xeb,12)]*2]),
      (0x338,THIRDS),(0x339,THIRDS),(0x33a,THIRDS),
      (0x33b,[[(BUFFER,0xe9,12)],[(BUFFER,0x2a0,24)]]),
      (0x33c,[[(RAW,0x2c8,24)]]),
      (0x33d,equal((0x319,16)))]
FIRST=0x3b6                                  # The records are numbered from here.
def record(area,number,parts):
    r=[0,0,area,number]+[0]*15+[1<<24]
    for kind,name,size in parts:r+=[0,kind,name,size*MB,0x10f]
    return r+[0,2,0xffffffff,0xffffffff,0x10f]
def edge():return [0,0xffff,0xffffffff]+[0]*16+[1<<24]
def build():
    n=FIRST;w=edge()+record(0x331,n,TOP)
    for area,ways in WAYS:
        for parts in ways:n+=1;w+=record(area,n,parts)
    w+=edge();return struct.pack('<%dI'%len(w),*w)
if __name__=='__main__':
    f=build();open(sys.argv[1],'wb').write(f);print(sys.argv[1],len(f),'bytes')
