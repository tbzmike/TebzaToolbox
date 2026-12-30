"""Synthetic crossing creases with independent luminance and graphic checks."""
from pathlib import Path
import numpy as np,tempfile,subprocess
from PIL import Image,ImageDraw,ImageFont
W,H=900,1200
im=Image.new('RGB',(W,H),(245,244,240));g=ImageDraw.Draw(im)
font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',25)
for j in range(25):
  g.text((65,60+j*43),f'{j+1:02d}  This document contains text and diagrams.',fill=(26,27,29),font=font)
g.rectangle((650,100,800,160),fill=(25,70,190));g.rectangle((610,900,800,980),fill=(185,45,35))
a=np.asarray(im);y,x=np.mgrid[:H,:W]
shade=(.85+.14*x/W)*(1-.39*np.exp(-((x-520)/12)**2))*(1-.44*np.exp(-((y-590)/14)**2))
scene=np.uint8(np.clip(a*shade[:,:,None],0,255))
with tempfile.TemporaryDirectory() as td:
 p=Path(td);(p/'input').write_bytes(Image.fromarray(scene).convert('RGBA').tobytes())
 js="""const D=require(process.argv[1]),fs=require('fs'),p=process.argv[2],image={width:900,height:1200,data:new Uint8ClampedArray(fs.readFileSync(p+'/input'))};for(let k of ['color','gentle'])fs.writeFileSync(p+'/'+k,D.enhance(image,k).data)"""
 subprocess.check_call(['node','-e',js,str(Path('assets/document-geometry.js').resolve()),td])
 def load(k):return np.frombuffer((p/k).read_bytes(),np.uint8).reshape(H,W,4)[:,:,:3]
 out,gentle=load('color'),load('gentle')
 # A blank left strip runs through horizontal crease; a bottom strip crosses vertical crease.
 samples=[(580,600,14,40),(1130,1160,517,523),(1130,1160,760,800)]
 def med(a):return [float(np.median(a[y:z,x:k])) for y,z,x,k in samples]
 print('paper cross-fold before/color/gentle',med(scene),med(out),med(gentle))
 assert min(med(out))>205 and max(med(out))-min(med(out))<35
 assert np.mean(np.abs(gentle.astype(float)-scene))<np.mean(np.abs(out.astype(float)-scene))
 assert np.sum((out[:,:,2].astype(int)-out[:,:,0])>60)>5000
 assert np.sum((out[:,:,0].astype(int)-out[:,:,1])>60)>10000
 assert np.sum(out[:,:,0]<90)>15000
 print('PASS two-axis crease illumination, gentle enhancement, text and colour preservation')
