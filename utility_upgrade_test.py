"""End-to-end utility checks through the actual packaged entry points."""
import os,base64,io,struct,wave
from pathlib import Path
from PIL import Image,ImageDraw
from playwright.sync_api import sync_playwright
def image(w,h,color):
 im=Image.new('RGB',(w,h),color);d=ImageDraw.Draw(im);d.rectangle((w//5,h//5,w*4//5,h*4//5),fill='white');d.text((w//3,h//3),'TEST',fill='black');f=io.BytesIO();im.save(f,'PNG');return f.getvalue()
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox','--use-fake-ui-for-media-stream','--use-fake-device-for-media-stream'])
 a=b.new_page(viewport={'width':360,'height':740},permissions=['camera'])
 errors=[];a.on('pageerror',lambda e:errors.append(str(e)))
 a.add_init_script("""window.exports=[];window.Native={read(){},enterTool(){},enabled(){return false},dark(){return false},action(){},exportFile(name,type,b){exports.push({name,type,b})}};""")
 a.goto(Path('assets/index.html').resolve().as_uri());a.set_default_timeout(15000)
 def open_tool(id):a.evaluate('id=>{home();openTool(id)}',id)
 def tap(name):a.get_by_role('button',name=name,exact=True).click()
 def ex(name):
  a.wait_for_function('name=>exports.some(e=>e.name===name)',arg=name)
  return base64.b64decode(a.evaluate('name=>exports.find(e=>e.name===name).b',name))
 open_tool('photo_editor');a.set_input_files('#image',{'name':'img.png','mimeType':'image/png','buffer':image(600,400,'red')});a.wait_for_function("()=>$('photoPreview').width===600")
 tap('Select crop');a.select_option('#photoRatio','1')
 r=a.locator('#photoPreview').bounding_box();a.mouse.move(r['x']+r['width']*.2,r['y']+r['height']*.15);a.mouse.down();a.mouse.move(r['x']+r['width']*.7,r['y']+r['height']*.85,steps=6);a.mouse.up();tap('Apply crop');tap('Rotate 90°');tap('Flip');a.locator('#photoSaturation').fill('0')
 a.select_option('#photoFormat','image/png');tap('Save image');out=Image.open(io.BytesIO(ex('edited.png'))).convert('RGB');assert abs(out.width-out.height)<=2 and 100<out.width<400;assert all(r==g==b for r,g,b in out.getdata())
 print('PASS photo gallery, touch crop, ratio, rotate/flip, desaturation and PNG output')
 open_tool('camera_scanner')
 # Imports exercise same on-change path as the native document picker.
 for k,(w,h) in enumerate([(600,450),(400,600)]):
  a.set_input_files('#docGalleryInput',{'name':f'page{k}.png','mimeType':'image/png','buffer':image(w,h,'gray')})
  a.wait_for_function("()=>!$('docResult').hidden&&!$('docReset').disabled");a.locator('#docReset').click()
  a.wait_for_function("()=>!$('docSave').disabled&&!$('docSave').hidden")
  if k==0:a.locator('#docAdd').click();a.wait_for_function("()=>$('docPages').textContent==='Pages (1)'")
 a.locator('#docPdf').click();pdf=ex('scan.pdf');assert pdf.startswith(b'%PDF')
 assert a.evaluate("""async()=>{let p=await PDFLib.PDFDocument.load(Uint8Array.from(atob(exports.find(x=>x.name==='scan.pdf').b),c=>c.charCodeAt(0)));return p.getPageCount()===2&&p.getPage(0).getWidth()>p.getPage(0).getHeight()&&p.getPage(1).getWidth()<p.getPage(1).getHeight()}""")
 print('PASS imported images, manual full-page check, combined two-page PDF in correct order')
 open_tool('pdf_editor')
 data=a.evaluate("""async()=>{let d=await PDFLib.PDFDocument.create();d.addPage([100,200]);d.addPage([200,300]);d.addPage([300,400]);return btoa(String.fromCharCode(...await d.save()))}""")
 a.set_input_files('#docs',{'name':'source.pdf','mimeType':'application/pdf','buffer':base64.b64decode(data)})
 tap('Inspect pages');a.wait_for_function("()=>document.querySelectorAll('.pdf-page-row').length===3")
 a.get_by_role('button',name='up page 3',exact=True).click();a.get_by_role('button',name='up page 2',exact=True).click();a.get_by_role('button',name='rotate page 1',exact=True).click();a.get_by_role('button',name='remove page 3',exact=True).click()
 a.locator('summary').filter(has_text='Text stamp').click();a.fill('#pdfStamp','Sample');a.check('#pdfNumbers');tap('Export PDF');ex('pages.pdf')
 assert a.evaluate("""async()=>{let p=await PDFLib.PDFDocument.load(Uint8Array.from(atob(exports.find(x=>x.name==='pages.pdf').b),c=>c.charCodeAt(0)));return p.getPageCount()===2&&p.getPage(0).getWidth()===300&&p.getPage(0).getRotation().angle===90&&p.getPage(1).getWidth()===100}""")
 print('PASS genuine PDF reorder, page deletion, rotation, stamp and numbering')
 open_tool('audio_editor')
 f=io.BytesIO()
 with wave.open(f,'wb') as w:
  w.setnchannels(2);w.setsampwidth(2);w.setframerate(8000);w.writeframes(struct.pack('<hh',8000,-4000)*8000)
 a.set_input_files('#song',{'name':'stereo.wav','mimeType':'audio/wav','buffer':f.getvalue()})
 a.wait_for_function("()=>$('audioDuration').textContent.includes('1.00 seconds')")
 a.fill('#a','0');a.fill('#b','0.5');a.fill('#audioFadeIn','0.1');a.fill('#audioFadeOut','0.1');a.fill('#audioGain','6');tap('Export stereo WAV')
 with wave.open(io.BytesIO(ex('trim-stereo.wav')),'rb') as w:
  assert w.getnchannels()==2 and abs(w.getnframes()/w.getframerate()-.5)<.002
  data=w.readframes(w.getnframes());samples=struct.unpack('<'+'h'*(len(data)//2),data);assert samples[0]==samples[1]==samples[-1]==samples[-2]==0;assert samples[len(samples)//2]>14000 and samples[len(samples)//2+1]<-6000
 print('PASS stereo trim, gain, fade in/out, real WAV structure and samples')
 open_tool('gps_speedometer');a.evaluate('positionUpdate(-25,28,3,36,null)');a.wait_for_timeout(1000);a.evaluate('positionUpdate(-25,28.0001,3,36,null)')
 d=a.evaluate('live.distance');assert 9<d<12
 a.evaluate('positionUpdate(-25,28.01,60,36,null);positionUpdate(-25,28.02,3,36,null)');assert a.evaluate('live.distance')==d
 a.select_option('#speedUnits','mph');assert a.evaluate('live.distance')==d and 'mph' in a.locator('#tripPeak').inner_text()
 tap('Stop GPS');a.evaluate('positionUpdate(-25,28.03,3,36,null)');assert a.evaluate('live.distance')==d
 tap('Export trip summary');assert b'distance_m,peak_kmh' in ex('trip.csv')
 print('PASS GPS trip integration, unreliable fix and stop boundary, mph, CSV')
 a.evaluate('home()');a.get_by_role('button',name='Categories and more').click();a.locator('#whatsNew').click();assert a.locator('#changeRows button').count()==5
 a.locator('#changeRows button').first.click();assert a.evaluate('current.id')=='camera_scanner'
 assert not errors,errors
 b.close()
