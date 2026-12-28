"""Actual Toolbox route with mocked camera and native gravity bridge, lifecycle checks."""
import math,os
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox','--autoplay-policy=no-user-gesture-required'])
 a=b.new_page(viewport={'width':360,'height':640},permissions=['camera'])
 errors=[];a.on('pageerror',lambda e:errors.append(str(e)))
 a.add_init_script("""window.streams=[];window.failPermission=false;window.mode=0;window.sensorAngle=45;window.shaky=false;window.motion=false;window.reads=[];window.lastCameraSpec=null;window.sensorJob=null;
 window.Native={read(n){reads.push(n);mode=n;clearInterval(sensorJob);if(n===309){let i=0;sensorJob=setInterval(()=>{let d=(sensorAngle+(shaky?(++i%2?4:-4):0))*Math.PI/180,g=motion?15:9.80665;window.horizontalSample?.(0,g*Math.cos(d),g*Math.sin(d))},90)}},enterTool(){clearInterval(sensorJob);mode=0},enabled(){return false},dark(){return false},copy(){},toggle(){return false}};
 navigator.mediaDevices.getUserMedia=async spec=>{lastCameraSpec=spec;if(failPermission){failPermission=false;throw new DOMException('Permission denied','NotAllowedError')}
 const c=document.createElement('canvas');c.width=1280;c.height=720;let g=c.getContext('2d');function draw(){g.fillStyle='#ccbba9';g.fillRect(0,0,c.width,c.height);g.fillStyle='#645b4d';g.fillRect(0,360,c.width,360)}
 draw();let s=c.captureStream(12),i=setInterval(draw,80),t=s.getVideoTracks()[0],stop=t.stop.bind(t);t.stop=()=>{clearInterval(i);stop()};streams.push(s);return s};""")
 a.goto(Path('assets/index.html').resolve().as_uri());a.set_default_timeout(10000)
 a.fill('#query','horizontal length');a.locator('[data-id=horizontal_length]').click()
 a.wait_for_function("()=>document.querySelector('#hlCamera')?.srcObject?.active===true && mode===309")
 assert a.evaluate("lastCameraSpec.video.facingMode.exact")== 'environment'
 assert a.locator('#hlView').is_visible() and a.locator('#hlHold').is_disabled()
 assert a.locator('#hlHeight').input_value()==''
 a.locator('#hlHeight').fill('1.5')
 a.wait_for_function("()=>document.querySelector('#hlDistance').textContent==='1.50 m'")
 assert a.locator('#hlHold').is_enabled()
 box=a.locator('#hlHold').bounding_box();assert box['y']+box['height']<=640,box
 a.evaluate('sensorAngle=30')
 a.wait_for_function("()=>document.querySelector('#hlDistance').textContent==='2.60 m'")
 a.evaluate('sensorAngle=4')
 a.wait_for_function("()=>document.querySelector('#hlStatus').textContent.includes('Aim farther down')")
 assert a.locator('#hlHold').is_disabled()
 a.evaluate('sensorAngle=-10')
 a.wait_for_function("()=>document.querySelector('#hlStatus').textContent.includes('Aim farther down')")
 a.evaluate('sensorAngle=45;shaky=true')
 a.wait_for_function("()=>document.querySelector('#hlStatus').textContent.includes('Hold the phone still')")
 assert a.locator('#hlHold').is_disabled()
 a.evaluate('shaky=false;motion=true')
 a.wait_for_function("()=>document.querySelector('#hlStatus').textContent.includes('Keep the phone still') || document.querySelector('#hlStatus').textContent.includes('Hold the phone still')")
 a.evaluate('motion=false')
 a.wait_for_function("()=>document.querySelector('#hlDistance').textContent==='1.50 m'")
 a.locator('#hlHold').click()
 assert a.locator('#hlDistance').inner_text()=='1.50 m'
 assert a.evaluate('mode===0 && streams.every(s=>!s.active)')
 a.locator('#hlStart').click();a.wait_for_function("()=>mode===309")
 a.evaluate('setToolForeground(false)');a.wait_for_function("()=>mode===0 && streams.every(s=>!s.active)")
 a.evaluate('setToolForeground(true)');a.wait_for_function("()=>mode===309")
 a.locator('#hlStop').click();assert a.evaluate('mode===0 && streams.every(s=>!s.active)')
 a.evaluate('home(); failPermission=true; openTool("horizontal_length")')
 a.wait_for_function("()=>document.querySelector('#hlStatus')?.textContent.includes('access denied')")
 assert a.evaluate('mode===0 && streams.every(s=>!s.active)')
 a.locator('#hlStart').click();a.wait_for_function("()=>mode===309")
 a.wait_for_function("()=>document.querySelector('#hlDistance').textContent==='1.50 m'")
 # Small landscape, optical center remains centered.
 a.set_viewport_size({'width':640,'height':360})
 box=a.locator('#hlHold').bounding_box();assert box['y']+box['height']<=360,box
 ret=a.locator('.hlReticle').bounding_box();v=a.locator('#hlView').bounding_box()
 assert abs((ret['x']+ret['width']/2)-(v['x']+v['width']/2))<2
 assert abs((ret['y']+ret['height']/2)-(v['y']+v['height']/2))<2
 a.evaluate('home()');assert a.evaluate('mode===0 && streams.every(s=>!s.active)')
 assert not errors,errors
 print('PASS horizontal search/tile, exact rear-camera intent, height calibration, 45°/30° estimates, horizon/motion guard, hold, denied/retry, background/leave teardown, small-screen camera controls and optical reticle.')
 b.close()
