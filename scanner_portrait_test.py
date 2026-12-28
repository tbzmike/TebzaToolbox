"""Actual app camera route with a tall >2200px camera frame and constrained screen."""
import os,base64,struct
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream','--autoplay-policy=no-user-gesture-required'])
 a=b.new_page(viewport={'width':320,'height':440},permissions=['camera'])
 errors=[];a.on('pageerror',lambda e:errors.append(str(e)))
 a.add_init_script("""window.Native={read(){},enterTool(){},enabled(){return false},dark(){return false}};window.streams=[];
 window.ImageCapture=undefined;
 navigator.mediaDevices.getUserMedia=async()=>{let c=document.createElement('canvas');c.width=1440;c.height=2560;let g=c.getContext('2d');g.fillStyle='#b2b3b1';g.fillRect(0,0,c.width,c.height);let s=c.captureStream(3);streams.push(s);setTimeout(()=>{g.fillRect(0,0,c.width,c.height)},100);return s};""")
 a.goto(Path('assets/index.html').resolve().as_uri());a.set_default_timeout(15000)
 a.fill('#query','Document scanner');a.locator('[data-id=camera_scanner]').click()
 a.wait_for_function("()=>document.querySelector('#docVideo').videoHeight===2560&&!document.querySelector('#docCapture').disabled")
 for w,h in [(320,440),(280,320),(640,300),(360,250)]:
  a.set_viewport_size({'width':w,'height':h});a.wait_for_timeout(200)
  r=a.locator('#docCapture').bounding_box();view=a.evaluate('({w:innerWidth,h:innerHeight,y:scrollY})');assert r['y']>=0 and r['y']+r['height']<=view['h']+.5 and view['y']==0,(r,view)
  v=a.locator('#docVideo').bounding_box();assert abs(v['width']/v['height']-1440/2560)<.02,(v,w,h)
 a.locator('#docCapture').click();a.wait_for_function("()=>!document.querySelector('#docCorners').hidden")
 assert a.evaluate("document.querySelector('#docImage').width===1440&&document.querySelector('#docImage').height===2560")
 assert a.evaluate("streams.every(s=>!s.active)")
 a.locator('#docReset').click();a.wait_for_function("()=>!document.querySelector('#docSave').disabled")
 assert a.evaluate("document.querySelector('#docImage').height>=2558")
 assert not errors,errors
 print('PASS true portrait 1440×2560 camera frame, shutter wholly visible no scrolling across four viewports, full frame retained and manual corner fallback, high-res enhancement and camera teardown.')
 b.close()
