# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
"""python make.py   writes res/drawable-nodpi/icon.png: a magnifying glass, 72x96 like umbraLUT's icon, but not its mark."""
import os
from PIL import Image,ImageDraw
K=8;W,H=72,96
im=Image.new('L',(W*K,H*K),0);d=ImageDraw.Draw(im)
d.ellipse([v*K for v in (12,22,48,58)],outline=255,width=7*K)
d.line([v*K for v in (43,53,58,68)],fill=255,width=9*K)
d.ellipse([v*K for v in (53.5,63.5,62.5,72.5)],fill=255)
o=Image.new('RGBA',(W,H),(255,255,255,0));o.putalpha(im.resize((W,H),Image.LANCZOS))
o.save(os.path.join(os.path.dirname(os.path.abspath(__file__)),'../res/drawable-nodpi/icon.png'),optimize=True)
