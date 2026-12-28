"""Browser regression for actual local WebView source, fake-device camera/mic and native bridge contracts."""
import os
from pathlib import Path
from playwright.sync_api import sync_playwright
CAMERA=['magnifier','mirror','night_camera','colour_detector','qr_scanner','text_scanner','ascii_camera','camera_scanner','motion_capture','stop_motion','gps_camera']
AUDIO=['sound_meter','instrument_tuner','microphone']
GPS=['gps_speedometer','my_location','path_tracker','gps_camera']
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream','--autoplay-policy=no-user-gesture-required'])
 ctx=b.new_context(viewport={'width':360,'height':800},permissions=['camera','microphone'])
 page=ctx.new_page();errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
 page.add_init_script("""window.nativeCalls=[];window.mediaCalls=[];window.streams=[];window.denyNext=false;window.delayNext=0;
 window.Native={read(m){nativeCalls.push(['read',m])},enterTool(id){nativeCalls.push(['entry',id])},enabled(){return false},dark(){return false},action(op,arg){nativeCalls.push([op,arg])},torch(){nativeCalls.push(['torch'])}};
 const original=navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);
 navigator.mediaDevices.getUserMedia=async spec=>{mediaCalls.push(spec);if(denyNext){denyNext=false;throw new DOMException('Denied test permission','NotAllowedError')}let s=await original(spec);streams.push(s);if(delayNext){let ms=delayNext;delayNext=0;await new Promise(r=>setTimeout(r,ms))}return s};
 """)
 page.goto(Path('assets/index.html').resolve().as_uri())
 page.set_default_timeout(8000)
 def wait(expr,arg=None):
  script=expr if '=>' in expr and expr.startswith('n=>') else ('()=>('+expr+')')
  for _ in range(80):
   if page.evaluate(script,arg):return
   page.wait_for_timeout(100)
  raise AssertionError('Timed out: '+expr+' | '+page.locator('body').inner_text()[:500])
 def open_tool(name):
  page.evaluate("id=>openTool(id)",name)
 def active(kind=None):
  return page.evaluate("kind=>streams.flatMap(s=>s.getTracks()).filter(t=>t.readyState==='live'&&(!kind||t.kind===kind)).length",kind)
 def stop_all():
  page.evaluate('home()');wait("streams.flatMap(s=>s.getTracks()).every(t=>t.readyState==='ended')")
 # Real user entry via search and actual tile, not a manual start-camera button.
 page.fill('#query','mirror');page.locator('[data-id=mirror]').click()
 wait("document.querySelector('video')?.srcObject?.active===true")
 assert active('video')==1
 # Explicit stop must stay stopped even across foreground toggling; re-entry immediately starts again.
 page.get_by_role('button',name='Stop',exact=True).click();assert active()==0
 page.evaluate('setToolForeground(false)');page.evaluate('setToolForeground(true)');page.wait_for_timeout(200);assert active()==0
 page.locator('#cameraStart').click();wait("document.querySelector('video')?.srcObject?.active===true")
 page.evaluate('setToolForeground(false)');wait("streams.flatMap(s=>s.getTracks()).every(t=>t.readyState==='ended')")
 page.evaluate('setToolForeground(true)');wait("document.querySelector('video')?.srcObject?.active===true")
 page.get_by_role('button',name='Freeze',exact=True).click();assert active()==0
 stop_all()
 for name in CAMERA:
  before=page.evaluate('mediaCalls.length');open_tool(name)
  wait('n=>mediaCalls.length===n+1',arg=before)
  wait("streams.flatMap(s=>s.getVideoTracks()).some(t=>t.readyState==='live')")
  assert active('video')==1,name
  if name=='gps_camera':wait("nativeCalls.some(c=>c[0]==='gps')")
  stop_all()
 for name in AUDIO:
  before=page.evaluate('mediaCalls.length');open_tool(name)
  wait('n=>mediaCalls.length===n+1',arg=before)
  wait("streams.flatMap(s=>s.getAudioTracks()).some(t=>t.readyState==='live')")
  assert active('audio')==1,name
  stop_all()
 # Permission denied then granted: pressing the retry control works without changing tools.
 page.evaluate('denyNext=true');open_tool('mirror')
 page.get_by_text('Camera access denied',exact=True).wait_for();assert active()==0
 page.locator('#cameraStart').click();wait("document.querySelector('video')?.srcObject?.active===true");stop_all()
 page.evaluate('denyNext=true');open_tool('sound_meter')
 page.get_by_text('Microphone access denied',exact=True).wait_for();assert active()==0
 page.locator('#micStart').click();wait("streams.flatMap(s=>s.getAudioTracks()).some(t=>t.readyState==='live')");stop_all()
 # Rapid navigation while permission/media acquisition is still pending must release late track.
 page.evaluate("delayNext=600;openTool('mirror')")
 wait("streams.flatMap(s=>s.getVideoTracks()).some(t=>t.readyState==='live')")
 page.evaluate('home()');wait("streams.flatMap(s=>s.getTracks()).every(t=>t.readyState==='ended')")
 # All native sensor tools enter and request their sensor mode without user action.
 live=page.evaluate('tools.filter(t=>typeof t.definition==="number").map(t=>[t.id,t.definition])')
 for name,mode in live:
  page.evaluate('nativeCalls.length=0');open_tool(name)
  assert page.evaluate("(d)=>nativeCalls.some(c=>c[0]==='read'&&c[1]===d)",mode),name
  assert not active()
  if mode>0:
   page.locator('#hold').click();assert page.evaluate("nativeCalls.at(-1)[1]===0")
   page.locator('#hold').click();assert page.evaluate("(d)=>nativeCalls.at(-1)[1]===d",mode)
  stop_all()
 for name in GPS[:-1]:
  page.evaluate('nativeCalls.length=0');open_tool(name)
  wait("nativeCalls.some(c=>c[0]==='gps')")
  page.get_by_role('button',name='Stop GPS').click()
  assert page.evaluate("nativeCalls.some(c=>c[0]==='gps_stop')")
  stop_all()
 # Tools whose intent is separate never automatically capture or transmit.
 for name in ['photo_editor','qr_generator','voice_recorder','speech_to_text','screen_recorder','ip_camera','walkie_talkie','wifi_call','device_control','ir_remote','file_transfer','tone_generator','metronome']:
  before=page.evaluate('mediaCalls.length');page.evaluate('nativeCalls.length=0');open_tool(name);page.wait_for_timeout(100)
  assert page.evaluate('mediaCalls.length')==before and active()==0,name
  assert not page.evaluate("nativeCalls.some(c=>['capture','listen','ir','torch'].includes(c[0]))"),name
  stop_all()
 page.evaluate('nativeCalls.length=0');open_tool('bluetooth_controller');wait("nativeCalls.some(c=>c[0]==='bt'&&c[1]==='')")
 assert not errors,errors
 print(f'PASS {len(CAMERA)} automatic camera previews, {len(AUDIO)} live audio tools, {len(live)} native modes, {len(GPS)} GPS tools, Bluetooth listing, denied/retry, background/leave/late stream cleanup and explicit capture exclusions')
 b.close()
