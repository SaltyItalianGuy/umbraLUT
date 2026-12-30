# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""python make.py PICTURE   writes SAMPLE.YUV, the picture that shows the looks in the side bar.
428x239, as the camera's own pixel pairs U Y0 V Y1 (BT.601, full range)."""
import sys,os
import numpy as np
from PIL import Image
def pairs(im,w,h,top):
    W,H=im.size;tall=min(H,W*h/w)                   # the width stays, the height is cut to fit
    y=(H-tall)*top;s=im.resize((w,h),Image.LANCZOS,box=(0,y,W,y+tall))
    a=np.asarray(s,float);r,g,b=a[...,0],a[...,1],a[...,2]
    Y=.299*r+.587*g+.114*b;U=(b-Y)/1.772+128;V=(r-Y)/1.402+128
    o=np.empty((h,w,2));o[...,1]=Y
    o[:,0::2,0]=(U[:,0::2]+U[:,1::2])/2;o[:,1::2,0]=(V[:,0::2]+V[:,1::2])/2
    return np.clip(np.rint(o),0,255).astype('uint8').tobytes()
im=Image.open(sys.argv[1]).convert('RGB')
d=pairs(im,428,239,.6)
open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'SAMPLE.YUV'),'wb').write(d);print(len(d))
