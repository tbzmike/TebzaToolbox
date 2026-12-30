"""Exercise the actual scanner route with a locally generated, moving camera stream."""
import os,re,base64
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream','--autoplay-policy=no-user-gesture-required'])
 a=b.new_page(viewport={'width':320,'height':480},permissions=['camera','microphone'])
 errors=[];a.on('pageerror',lambda e:errors.append(str(e)))
 a.add_init_script("""window.streams=[];window.exports=[];window.failPermission=false;window.blank=false;window.offset=0;
 window.Native={read(){},enterTool(){},enabled(){return false},dark(){return false},exportFile(name,type,b){exports.push({name,type,b})}};
 navigator.mediaDevices.getUserMedia=async()=>{if(failPermission){failPermission=false;throw new DOMException('Permission denied','NotAllowedError')}
 const c=document.createElement('canvas');c.width=800;c.height=640;let g=c.getContext('2d');
 function draw(){g.fillStyle='#393c43';g.fillRect(0,0,800,640);if(!blank){let dx=offset;g.beginPath();g.moveTo(120+dx,65);g.lineTo(640+dx,135);g.lineTo(695+dx,560);g.lineTo(98+dx,520);g.closePath();let gr=g.createLinearGradient(90,0,700,640);gr.addColorStop(0,'#b7b5ae');gr.addColorStop(1,'#f2f2e8');g.fillStyle=gr;g.fill();g.fillStyle='#141b20';for(let y=210;y<455;y+=28)g.fillRect(215+dx,y,330,7);g.fillStyle='#1d69dd';g.fillRect(330+dx,280,90,75)} }
 draw();let s=c.captureStream(12),i=setInterval(draw,80),t=s.getVideoTracks()[0],stop=t.stop.bind(t);t.stop=()=>{clearInterval(i);stop()};streams.push(s);return s};
 """)
 a.goto(Path('assets/index.html').resolve().as_uri());a.set_default_timeout(10000)
 # Open using the shipping app's actual search/tile path, with already granted permissions.
 a.fill('#query','document scanner');a.locator('[data-id=camera_scanner]').click()
 a.wait_for_function("()=>document.querySelector('#docVideo')?.srcObject?.active===true && document.querySelector('#docHint').textContent.includes('Page edges found')")
 assert a.locator('#docCapture').is_enabled() and not a.locator('#cameraStart').is_visible()
 def assert_shutter():
  assert a.locator('#docCapture').is_visible() and a.locator('#docCapture').is_enabled()
  r=a.locator('#docCapture').bounding_box();view=a.evaluate('({w:innerWidth,h:innerHeight,y:scrollY})')
  assert r['x']>=0 and r['y']>=0 and r['x']+r['width']<=view['w']+.5 and r['y']+r['height']<=view['h']+.5 and view['y']==0,(r,view)
 for width,height in [(320,480),(280,340),(640,320),(360,250),(320,480)]:
  a.set_viewport_size({'width':width,'height':height});a.wait_for_timeout(200);assert_shutter()
 # Overlay follows the page, never captures by itself.
 a.wait_for_function("()=>document.querySelector('#docOverlay').width===800")
 edge=a.locator('#docOverlay').evaluate("c=>c.toDataURL()");a.evaluate('offset=35')
 a.wait_for_function("(edge)=>document.querySelector('#docOverlay').toDataURL()!==edge",arg=edge)
 assert not a.locator('#docResult').is_visible()
 a.locator('#docCapture').click();a.wait_for_function("()=>!document.querySelector('#docResult').hidden");
 if a.locator('#docCorners').is_visible():a.locator('#docApply').click()
 a.wait_for_function("()=>!document.querySelector('#docSave').disabled")
 assert a.locator('#docResult').is_visible() and a.evaluate("streams.every(s=>!s.active)")
 im=a.locator('#docImage');print('corrected size',im.evaluate('c=>[c.width,c.height]'))
 assert im.evaluate('c=>c.width < 750 && c.height < 600')
 assert im.evaluate("""c=>{let d=c.getContext('2d').getImageData(0,0,c.width,c.height).data,n=0;for(let i=0;i<d.length;i+=4)if(d[i+2]-d[i]>75&&d[i+2]>d[i+1])n++;return n>200}""")
 a.locator('#docFilter').select_option('gray');a.wait_for_function("()=>!document.querySelector('#docSave').disabled")
 assert im.evaluate("""c=>{let d=c.getContext('2d').getImageData(0,0,c.width,c.height).data;for(let i=0;i<d.length;i+=4)if(d[i]!==d[i+1]||d[i]!==d[i+2])return false;return true}""")
 a.locator('#docFilter').select_option('color');a.wait_for_function("()=>!document.querySelector('#docSave').disabled")
 a.locator('#docAdjust').click();assert a.locator('#docCorners').is_visible()
 # Actual pointer moves a detected corner; Apply crops and hides handles.
 box=a.locator('#docCorners').bounding_box();x=box['x']+box['width']*.19;y=box['y']+box['height']*.10
 a.mouse.move(x,y);a.mouse.down();assert a.locator('#docLoupe').is_visible();a.mouse.move(x+10,y+12,steps=4);a.mouse.up();assert not a.locator('#docLoupe').is_visible()
 a.locator('#docApply').click();a.wait_for_function("()=>!document.querySelector('#docSave').disabled")
 assert not a.locator('#docCorners').is_visible()
 a.locator('#docRotate').click();a.wait_for_function("()=>!document.querySelector('#docSave').disabled")
 a.locator('#docSave').click();a.wait_for_function("()=>exports.some(x=>x.type==='image/jpeg')")
 a.locator('#docPdf').click();a.wait_for_function("()=>exports.some(x=>x.type==='application/pdf')",timeout=15000)
 pdf=base64.b64decode(a.evaluate("exports.find(x=>x.type==='application/pdf').b"));assert pdf.startswith(b'%PDF-')
 # Blank/no-page fallback retains full frame; use manual corners.
 a.evaluate('blank=true');a.locator('#docRetake').click();a.wait_for_function("()=>document.querySelector('#docHint').textContent.includes('manual crop')")
 a.locator('#docCapture').click();a.wait_for_function("()=>!document.querySelector('#docResult').hidden")
 assert a.locator('#docCorners').is_visible() and a.locator('#docReset').is_visible()
 assert a.locator('#answer').inner_text()=='No clear page detected'
 assert im.evaluate('c=>c.width>=798 && c.height>=638')
 a.locator('#docReset').click();a.wait_for_function("()=>!document.querySelector('#docSave').disabled")
 # Actual foreground teardown and re-entry.
 a.locator('#docRetake').click();a.wait_for_function("()=>document.querySelector('#docVideo')?.srcObject?.active===true")
 a.evaluate('setToolForeground(false)');a.wait_for_function("()=>streams.every(s=>!s.active)")
 a.evaluate('setToolForeground(true)');a.wait_for_function("()=>document.querySelector('#docVideo')?.srcObject?.active===true")
 a.locator('#docStop').click();assert a.evaluate("streams.every(s=>!s.active)")
 a.evaluate('home();failPermission=true;openTool("camera_scanner")');a.wait_for_function("()=>document.querySelector('#answer').textContent==='Camera access denied'")
 a.locator('#cameraStart').click();a.wait_for_function("()=>document.querySelector('#docVideo')?.srcObject?.active===true")
 a.evaluate('home()');a.wait_for_function("()=>streams.every(s=>!s.active)")
 # Automatic capture is optional, requires several stable high-confidence frames.
 a.evaluate('home();blank=false;offset=0;openTool("camera_scanner")')
 a.wait_for_function("()=>$('docHint').textContent.includes('Page edges found')")
 assert a.locator('#docAutoCapture').get_attribute('aria-pressed')=='false'
 a.locator('#docAutoCapture').click()
 a.wait_for_function("()=>!$('docResult').hidden",timeout=15000)
 assert a.evaluate("streams.every(s=>!s.active)")
 a.evaluate('home()')
 assert not errors,errors
 print('PASS precision corner loupe, opt-in stable auto capture')
 print('PASS shutter wholly visible at five viewport sizes before click, including portrait/landscape and reduced keyboard-like viewport; search/tile, authorized live camera, moving edge overlay, explicit capture, correction + color/gray, drag corner, rotate, JPG/PDF export, fallback, permission deny/retry, background/exit cleanup')
 b.close()
