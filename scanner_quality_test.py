"""Independent, deterministic simulated paper with nonuniform hard shade,
crease and bowed text. Scores actual output pixels, not just route startup."""
from pathlib import Path
import numpy as np, tempfile, subprocess, json, os
from PIL import Image,ImageDraw,ImageFont,ImageFilter
W,H=780,1000
im=Image.new('RGB',(W,H),(244,242,238));d=ImageDraw.Draw(im);font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',24)
ys=[100,147,201,264,294,343,415,462,520,599,642,685,759,818,872]
for i,y in enumerate(ys):
 d.text((54,y),('The quick brown fox jumps over the lazy dog. '+str(i)).ljust(52),fill=(28,29,30),font=font)
d.rectangle((60,20,200,62),fill=(30,80,195));d.rectangle((540,920,735,974),fill=(182,40,30))
orig=np.asarray(im)
y,x=np.mgrid[0:H,0:W];curve=(26*((x-W*.5)/(W*.5))**2-11).astype(int)
warped=orig[np.clip(y-curve,0,H-1),x]
shade=np.where(x<340,.51,1.)*(.86+.14*y/H)*(1-.38*np.exp(-((x-493)/11)**2))
scene=np.clip(warped*shade[:,:,None],0,255).astype(np.uint8)
rng=np.random.default_rng(71);scene=np.clip(scene.astype(float)+rng.normal(0,1.2,scene.shape),0,255).astype(np.uint8)
with tempfile.TemporaryDirectory() as td:
 p=Path(td);(p/'sample').write_bytes(Image.fromarray(scene).convert('RGBA').tobytes())
 js=r'''
const D=require(process.argv[1]),fs=require('fs'),p=process.argv[2],image={width:780,height:1000,data:new Uint8ClampedArray(fs.readFileSync(p+'/sample'))};
let f=D.flatten(image);console.log(JSON.stringify({flatten:f.applied}));fs.writeFileSync(p+'/flat',f.image.data);fs.writeFileSync(p+'/enhanced',D.enhance(image).data);fs.writeFileSync(p+'/final',D.enhance(f.image).data);
'''
 result=json.loads(subprocess.check_output(['node','-e',js,str(Path('assets/document-geometry.js').resolve()),td]))
 def load(name):return np.frombuffer((p/name).read_bytes(),np.uint8).reshape(H,W,4)[:,:,:3]
 flat,enh,final=map(load,['flat','enhanced','final'])
 # On actual clean blank margins compare light and dark paper, including crease.
 def reference(a):
  return [float(np.median(a[100:880,u:v])) for u,v in [(12,45),(495,499),(740,770)]]
 # The crease line can cross print. Blank horizontal bands independently check.
 samples=[(20,70),(900,915)]
 def paper(a):
  return [float(np.median(np.concatenate([a[u:v,x:z].reshape(-1,3) for u,v in samples]))) for x,z in [(12,45),(489,497),(740,770)]]
 base,restored=paper(scene),paper(enh);print('paper light levels old/new',base,restored)
 assert min(restored)>212 and max(restored)-min(restored)<30,(base,restored)
 assert np.sum((enh[:,:,2].astype(int)-enh[:,:,0])>60)>1000
 assert np.sum((enh[:,:,0].astype(int)-enh[:,:,1])>60)>1000
 # Quantify baseline displacement on an independent set of narrow text bands.
 def alignment(a):
  gray=np.mean(a,axis=2);p=[]
  for x0,x1 in [(72,145),(310,400),(520,590)]:
   q=np.mean(gray[:,x0:x1]<68,axis=1);p.append(q)
  def shift(a,b):
   return max(range(-35,36),key=lambda i:np.corrcoef(a[100:860],b[100+i:860+i])[0,1])
  return [shift(p[1],p[0]),shift(p[1],p[2])]
 old=alignment(warped);new=alignment(flat);print('text line displacement',old,new,'applied',result['flatten'])
 assert result['flatten'] and sum(map(abs,new))<sum(map(abs,old))*.65,(old,new,result)
 if os.environ.get('FIXTURE_DIR'):
  for name,a in [('input',scene),('corrected',final)]:Image.fromarray(a).save(Path(os.environ['FIXTURE_DIR'])/(name+'.jpg'))
 print('PASS hard shadow, narrow fold, repeated bowed text, graphic colour')
