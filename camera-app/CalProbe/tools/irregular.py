# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""Writes CalProbe/irregular.h: thresholds for the LUT blending without a visible pattern. python irregular.py outfile
64 rows of 64 pixel pairs, bytes in memory order U Y0 V Y1. Every value is used equally often."""
import numpy as np,sys
def blue(h,w,seed):
    r=np.random.default_rng(seed).random((h,w));f=np.hypot(np.fft.fftfreq(h)[:,None],np.fft.fftfreq(w))
    for _ in range(12):r=np.fft.ifft2(np.fft.fft2(r)*(1-np.exp(-(f/.28)**4))).real.ravel().argsort().argsort().reshape(h,w)/h/w
    return (r*16).astype(np.uint32)
y=blue(64,128,3);u=blue(64,64,1);v=blue(64,64,2);t=u|y[:,::2]<<8|v<<16|y[:,1::2]<<24
for c in(u,v,y):assert (np.bincount(c.ravel())*16==c.size).all()
out='// Made by tools/irregular.py. 0 to 3 for 64 steps, 0 or 1 for 128 steps, 0 to 15 for uneven steps.\n'
for n,q in(('IRREGULAR64',t>>2&0x03030303),('IRREGULAR128',t>>3&0x01010101),('IRREGULAR16',t)):
    out+='static const uint32_t %s[64][64]={\n'%n+',\n'.join('{'+','.join('0x%08xu'%x for x in r)+'}' for r in q)+'};\n'
open(sys.argv[1],'w',newline='\n').write(out)
