# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""python make.py   writes res/drawable-nodpi/icon.png for the a7's list of apps.
The list shows a 72x96 picture dot for dot (seen on the a7, 2026-12-25). The icons in Sony's downloadable apps are squeezed for other
cameras: a circle is 60 wide and 80 high there, so copying them looks stretched on the a7. Here everything is drawn as it should look,
in the middle of the 72x96, where the a7's own round icons (about 68 across) sit too.
The mark is the one of Alder Studio, in white, without a box around it."""
import os
from PIL import Image,ImageDraw
K=8;W,H=72,96;STROKE,STEP,LEAN,HIGH=10,20,16,46
im=Image.new('L',(W*K,H*K),0);d=ImageDraw.Draw(im)
left=(W-(STROKE+2*STEP+LEAN))/2;top=(H-HIGH)/2
for n in range(3):
    x=left+n*STEP
    d.polygon([(a*K,b*K) for a,b in ((x,top+HIGH),(x+STROKE,top+HIGH),(x+STROKE+LEAN,top),(x+LEAN,top))],fill=255)
o=Image.new('RGBA',(W,H),(255,255,255,0));o.putalpha(im.resize((W,H),Image.LANCZOS))
o.save(os.path.join(os.path.dirname(os.path.abspath(__file__)),'../res/drawable-nodpi/icon.png'),optimize=True)
