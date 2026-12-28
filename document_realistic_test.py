"""Deterministic original simulated-camera document fixtures; no user photos or external assets.
Run with Python + Pillow/numpy and Node. Photos simulate perspective, texture, sensor
noise, shadows, clutter and text/logo detail; confidence is not a physical-camera claim.
"""
import json, math, os, subprocess, sys, tempfile
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
ROOT=Path(__file__).resolve().parent
rng=np.random.default_rng(124)
W,H=960,720
yy,xx=np.mgrid[0:H,0:W]
def font(size,bold=False):
 return ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans'+('-Bold' if bold else '')+'.ttf',size)
def paper(base):
 im=Image.new('RGB',(600,820),base);g=ImageDraw.Draw(im);dark=sum(base)/3<120
 ink=(235,234,232) if dark else (37,40,45)
 g.text((45,32),'A field notebook',font=font(30,True),fill=ink)
 g.text((45,80),'December — sample record',font=font(19),fill=ink)
 g.line((45,117,553,117),fill=ink,width=2)
 g.rounded_rectangle((430,32,552,98),radius=5,fill=(30,100,205));g.text((446,49),'LAB',font=font(22,True),fill=(250,250,250))
 for y in range(145,748,33):
  g.text((46,y),f'{(y-145)//33+1:02d}  Clear notes, useful details, simple records.',font=font(18),fill=ink)
 g.rectangle((43,745,550,785),fill=(151,45,55));g.text((66,751),'Original graphic — preserve colour',font=font(20,True),fill=(255,245,239))
 return im
def coefficients(q):
 # Solve inverse projective mapping (scene -> source paper).
 pts=np.asarray(q)*[W-1,H-1];uv=np.array([[0,0],[599,0],[599,819],[0,819]],float)
 mat=[];vec=[]
 for (x,y),(u,v) in zip(pts,uv):
  mat.extend([[x,y,1,0,0,0,-u*x,-u*y],[0,0,0,x,y,1,-v*x,-v*y]]);vec.extend([u,v])
 return np.linalg.solve(mat,vec)
def scene(q,bg,base,kind='plain',shade=False,clutter=False):
 a=xx/W;b=yy/H
 if kind=='wood':
  grain=7*np.sin(yy*.105+1.5*np.sin(xx*.032))+3*np.cos(yy*.47)+4*np.sin(yy*.023+xx*.006)
 elif kind=='marble':grain=2.0*np.sin(xx*.026+3*np.sin(yy*.022))+1.5*np.cos(yy*.042)
 else:grain=1.6*np.sin(xx*.04)+1.1*np.cos(yy*.052)
 backdrop=np.asarray(bg,dtype=float).reshape(1,1,3)+grain[:,:,None]+(10*(a-.5)+6*(b-.5))[:,:,None]
 canvas=Image.fromarray(np.clip(backdrop,0,255).astype('uint8'))
 if clutter:
  g=ImageDraw.Draw(canvas);g.rounded_rectangle((8,40,135,540),radius=18,fill=(79,109,95),outline=(100,120,110),width=7)
  g.ellipse((780,18,1040,215),fill=(190,165,117),outline=(233,218,180),width=8)
  g.line((44,675,550,662),fill=(75,55,28),width=12)
 if q is not None:
  coeff=coefficients(q)
  page=paper(base).transform((W,H),Image.Transform.PERSPECTIVE,coeff,Image.Resampling.BICUBIC)
  mask=Image.new('L',(600,820),255).transform((W,H),Image.Transform.PERSPECTIVE,coeff,Image.Resampling.BICUBIC)
  # Contact shadow barely extends beyond the page; makes subtle sheet edges visible.
  shadow=Image.new('L',(W,H),0);shadow.paste(mask,(4,5));shadow=shadow.filter(ImageFilter.GaussianBlur(5))
  canvas=Image.composite(Image.new('RGB',(W,H),(12,15,19)),canvas,shadow.point(lambda z:int(z*.12)))
  canvas=Image.composite(page,canvas,mask)
 ar=np.asarray(canvas,dtype=float)
 light=.94+.12*a+.035*b
 if shade:
  # Soft diagonal partial shadow across both paper and tabletop.
  light*=1-.38*(1/(1+np.exp((a-.55+.21*b)*26)))
 ar*=light[:,:,None]
 ar+=rng.normal(0,1.65,ar.shape)
 return Image.fromarray(np.clip(ar,0,255).astype('uint8')).filter(ImageFilter.GaussianBlur(.65))

cases=[
 ('wood_dark_table',[[.23,.08],[.81,.16],[.83,.91],[.14,.80]],(82,61,47),(233,232,226),'wood',True,True),
 ('white_on_white',[[.19,.07],[.79,.15],[.86,.92],[.13,.87]],(225,225,222),(239,238,235),'marble',False,False),
 ('low_contrast_shadow',[[.24,.10],[.81,.20],[.77,.94],[.12,.77]],(211,209,205),(233,231,226),'marble',True,False),
 ('rotated_blue_desk',[[.45,.06],[.86,.35],[.67,.92],[.11,.62]],(136,164,181),(236,232,219),'plain',True,True),
 ('dark_page_light_table',[[.23,.12],[.72,.08],[.83,.88],[.16,.92]],(214,210,198),(53,58,61),'plain',False,False),
 ('clutter_high_contrast',[[.23,.18],[.77,.13],[.85,.86],[.19,.80]],(74,83,86),(244,242,231),'marble',False,True),
 ('partial_out_of_frame',[[-.15,.05],[.78,.13],[.86,.94],[-.10,.90]],(78,62,58),(237,234,230),'wood',False,False),
 ('no_document_wood',None,(128,103,73),(237,234,230),'wood',True,False),
 ('no_document_clutter',None,(152,150,143),(237,234,230),'marble',False,True),
 ('uniform_desk',None,(220,220,220),(237,234,230),'plain',False,False),
]
with tempfile.TemporaryDirectory() as td:
 records=[]
 for name,q,bg,base,kind,shade,clutter in cases:
  image=scene(q,bg,base,kind,shade,clutter)
  if os.environ.get('FIXTURE_DIR'):image.save(str(Path(os.environ['FIXTURE_DIR'])/(name+'.jpg')),quality=90)
  if q and name!='partial_out_of_frame':
   path=Path(td)/(name+'full.rgba');path.write_bytes(np.asarray(image.convert('RGBA'),dtype=np.uint8).tobytes());records.append({'name':name+'-quality','size':W,'w':W,'h':H,'path':str(path),'expected':q,'quality':True})
  for size in (208,360):
   ar=np.asarray(image.resize((size,round(H/W*size)),Image.Resampling.LANCZOS).convert('RGBA'),dtype=np.uint8)
   path=Path(td)/(name+str(size)+'.rgba');path.write_bytes(ar.tobytes());records.append({'name':name,'size':size,'w':ar.shape[1],'h':ar.shape[0],'path':str(path),'expected':q if q and name!='partial_out_of_frame' else None})
 # Baseline optional to permit clean source runs with no previous archive.
 baseline=os.environ.get('BASELINE_GEOMETRY')
 test=r"""
const fs=require('fs'),D=require(process.argv[1]),baseline=process.argv[2]?require(process.argv[2]):null,records=JSON.parse(fs.readFileSync(0,'utf8'));
const err=(q,r)=>{if(!r)return null;let p=r.corners;return Math.min(...Array.from({length:4},(_,j)=>Math.max(...q.map((x,i)=>Math.hypot(x[0]-p[(i+j)%4].x,x[1]-p[(i+j)%4].y)))))};
const report=[];
function stats(img){
 let samples=[[],[]],blue=0,red=0,ink=0,paper=0,n=0,{width:w,height:h,data:d}=img
 for(let y=0;y<h;y+=2)for(let x=0;x<w;x+=2){let i=(y*w+x)*4,r=d[i],g=d[i+1],b=d[i+2],u=x/w,v=y/h,l=(r*54+g*183+b*19)>>8
 if(v>.16&&v<.85&&(u>.025&&u<.065||u>.94&&u<.975))samples[u>.5?1:0].push(l)
 if(v>.02&&v<.15&&u>.70&&u<.94&&b-r>60&&b-g>40)blue++
 if(v>.90&&v<.96&&u>.1&&u<.9&&r-g>45&&r-b>35)red++
 if(v>.2&&v<.85&&u>.09&&u<.9){if(l<65)ink++;if(l>210)paper++;n++}
 }
 let med=samples.map(x=>{x.sort((a,b)=>a-b);return x[Math.floor(x.length*.5)]})
 return {med,spread:Math.abs(med[0]-med[1]),blue,red,ink,paper,n}
}
for(let r of records){let img={width:r.w,height:r.h,data:new Uint8ClampedArray(fs.readFileSync(r.path))};
 if(r.quality){let p=D.rectify(img,r.expected.map(([x,y])=>({x,y}))),old=stats(p),enhanced=stats(D.enhance(p,'color')),reference=baseline?stats(baseline.enhance(p,'color')):null;report.push({name:r.name,quality:true,old,enhanced,reference,original:D.enhance(p,'original')===p});continue}
 let start=performance.now(),a=D.detect(img),ms=performance.now()-start,b=baseline?.detect(img);report.push({name:r.name,size:r.size,error:r.expected?err(r.expected,a):null,found:!!a,method:a?.method,confidence:a?.confidence,corners:a?.corners,ms,baselineError:r.expected?err(r.expected,b):null,baselineFound:!!b})}
console.log(JSON.stringify(report))
"""
 result=json.loads(subprocess.check_output(['node','-e',test,str(ROOT/'assets/document-geometry.js'),baseline or ''],input=json.dumps(records).encode()))
 for r in result:
  if r.get('quality'):print('QUALITY',r);continue
  print(f"{r['name']:23} {r['size']} {'found' if r['found'] else 'none ':5} err={r['error'] if r['error'] is not None else '—'} method={r.get('method','—')} confidence={r.get('confidence','—')} {r['ms']:.1f}ms baseline={r['baselineError'] if r['baselineFound'] else 'none'}")
 quality=[r for r in result if r.get('quality')];result=[r for r in result if not r.get('quality')]
 for r in quality:
  old,enh=r['old'],r['enhanced']
  assert r['original'] and enh['blue']>=old['blue']*.88 and enh['red']>=old['red']*.88,(r['name'],'graphics',old,enh)
  if 'dark_page' not in r['name']:
   assert min(enh['med'])>=min(old['med']) and max(enh['med'])>210,(r['name'],'paper',old,enh)
   if old['spread']>25:assert enh['spread']<old['spread']*.8,(r['name'],'shadow',old,enh)
 found=[r for r in result if not r['name'].startswith(('no_document','uniform','partial'))]
 missing=[r for r in found if r['error'] is None or r['error']>.085]
 false=[r for r in result if r['name'].startswith(('no_document','uniform','partial')) and r['found']]
 print('Accuracy',len(found)-len(missing),'/',len(found),'false crops',len(false),'/',len(result)-len(found))
 for r in missing: print('MISS',r)
 if missing or false:sys.exit(1)
