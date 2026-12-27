from playwright.sync_api import sync_playwright
import os,base64
from pathlib import Path
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream'])
 a=b.new_page(viewport={'width':360,'height':780},permissions=['camera','microphone'])
 errors=[]
 a.on('pageerror',lambda e:errors.append(str(e)))
 a.on('console',lambda m:print(m.text[:160]) if m.type=='error' else None)
 a.goto(Path('assets/index.html').resolve().as_uri())
 a.set_default_timeout(3500)
 def tool(id):a.evaluate("openTool('%s')"%id)
 def shot(name):a.screenshot(path='/tmp/'+name+'.png')
 tool('colour_detector')
 a.wait_for_timeout(700)
 print('Camera',a.inner_text('#cdstatus'),a.inner_text('#cdname'))
 assert a.evaluate("!!document.querySelector('#feed').srcObject")
 a.click('#freeze')
 assert a.inner_text('#freeze')=='Resume'
 a.click('#readout');a.click('#keep');a.click('#dismiss')
 a.click('#freeze');a.wait_for_timeout(450)
 assert a.inner_text('#freeze')=='Freeze'
 a.get_by_text('Photo',exact=True).click()
 img=a.evaluate("""()=>{let c=document.createElement('canvas');c.width=360;c.height=660;let g=c.getContext('2d');g.fillStyle='#577955';g.fillRect(0,0,360,660);g.fillStyle='#DC1721';g.fillRect(0,0,110,660);g.fillStyle='#1958ef';g.fillRect(250,0,110,660);return c.toDataURL().split(',')[1]}""")
 a.set_input_files('#cdfile',{'name':'colours.png','mimeType':'image/png','buffer':base64.b64decode(img)})
 a.wait_for_timeout(250)
 print('photo',a.inner_text('#cdname'));shot('photo')
 assert 'green' in a.inner_text('#cdname').lower()
 for x,name in [(68,'red'),(293,'blue')]:
  a.mouse.click(x,365)
  assert name in a.inner_text('#cdname').lower(),a.inner_text('#cdname')
 a.click('#readout');a.click('#keep');a.click('#dismiss')
 for k in ['Material','Gradient','Custom']:
  a.get_by_text(k,exact=True).first.click()
  shot(k)
 a.click('#cdback')
 for id,cmd in [('light_meter','sample(5,650,0,0,3)'),('compass','sample(11,46,0,0,3)'),('rectangle',"Array.from($('body').querySelectorAll('button'))[0].click()"),('length',''),('stopwatch',''),('path_tracker','positionUpdate(-25,28,3,1,1);positionUpdate(-25.001,28.001,2,1,2)'),('calculator',''),('camera_scanner',''),('metal_detector','sample(102,30,2,0,3);sample(102,59,1,0,3)')]:
  tool(id)
  if cmd:a.evaluate(cmd)
  shot(id)
 print('errors',errors);assert not errors
 b.close()
