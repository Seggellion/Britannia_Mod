"""Original parchment mill-deed icon, no alteration of supplied raster assets."""
from pathlib import Path
from PIL import Image, ImageDraw
root=Path(__file__).resolve().parents[1]
image=Image.new('RGBA',(32,32)); d=ImageDraw.Draw(image)
d.polygon([(6,3),(25,3),(27,7),(25,28),(8,29),(5,25)],fill='#664c30')
d.polygon([(7,4),(24,4),(25,8),(24,27),(9,28),(6,24)],fill='#d8bf89')
d.line([(9,6),(21,6)],fill='#f3dfb2',width=2)
d.polygon([(10,18),(11,10),(21,10),(23,18)],fill='#6e4a2e')
d.ellipse((11,8,21,12),fill='#a78752',outline='#543c27')
d.line((12,18,11,23),fill='#543c27',width=2);d.line((21,18,22,23),fill='#543c27',width=2)
d.line((11,20,23,20),fill='#543c27',width=2)
d.ellipse((11,17,17,23),outline='#5e4932',width=2)
d.line((14,20,20,20),fill='#e0cca3');d.line((20,20,20,16),fill='#e0cca3')
d.ellipse((22,24,27,29),fill='#943e32',outline='#592a23')
image.save(root/'src/main/resources/assets/britannia_mod/textures/item/baking/grain_mill_deed.png')
