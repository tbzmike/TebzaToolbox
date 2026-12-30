from playwright.sync_api import sync_playwright
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
import os,threading
class Handler(SimpleHTTPRequestHandler):
 def log_message(self,*args): pass
os.chdir('assets')
server=ThreadingHTTPServer(('127.0.0.1',0),Handler)
threading.Thread(target=server.serve_forever,daemon=True).start()
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox','--allow-loopback-in-peer-connection','--disable-features=WebRtcHideLocalIpsWithMdns','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream','--autoplay-policy=no-user-gesture-required'])
 ctx=b.new_context(viewport={'width':360,'height':800},permissions=['camera','microphone'])
 def new():
  a=ctx.new_page()
  a.on('pageerror',lambda e:print('Error',e))
  a.on('console',lambda msg: print(msg.text[:240]) if msg.type=='error' else None)
  a.add_init_script("window.Native={read(){},enabled(){return false},copy(t){window.copied=t},exportFile(n,m,t){window.file=t}}")
  a.goto('http://127.0.0.1:%s/'%server.server_port)
  return a
 a=new()
 for width in (320,360,412):
  a.set_viewport_size({'width':width,'height':800})
  for dark in ('light','dark'):
   a.emulate_media(color_scheme=dark)
   a.wait_for_timeout(70)
   assert a.evaluate("Array.from(document.querySelectorAll('nav button')).every(e=>e.scrollWidth<=e.clientWidth+1)&&document.body.scrollWidth===innerWidth")
   a.screenshot(path='/tmp/%s%s.png'%(dark,width))
 def tool(id):a.evaluate("openTool('%s')"%id)
 def tap(label):a.get_by_role('button',name=label,exact=True).click(timeout=2500)
 tool('qr_generator');a.fill('#qrtext','Tebza Toolbox');tap('Create QR');a.wait_for_timeout(300);print('qr',a.inner_text('#answer'))
 tool('magnifier');tap('Start camera');a.wait_for_timeout(600);print('camera',a.inner_text('#answer'))
 tool('sound_meter');tap('Start');a.wait_for_timeout(650);print('audio',a.inner_text('#answer'))
 tool('document_editor');a.fill('#document','Test');tap('Export ODT');a.wait_for_timeout(250);print('ODT',a.evaluate('window.file?.length'))
 tool('text_scanner')
 a.evaluate("""()=>{let c=document.querySelector('canvas'),x=c.getContext('2d');x.fillStyle='white';x.fillRect(0,0,640,480);x.fillStyle='black';x.font='54px sans-serif';x.fillText('Tebza Toolbox',30,200);ocr(c)}""")
 a.wait_for_timeout(2500);print('OCR',a.inner_text('#answer'))
 g=new()
 for page in (a,g):
  page.evaluate("openTool('file_transfer')");page.get_by_role("button",name="Toolbox-to-Toolbox",exact=True).click()
 a.set_input_files('#share',{'name':'sample.txt','mimeType':'text/plain','buffer':b'Tebza'})
 tap('Create offer')
 a.wait_for_timeout(3800)
 g.fill('#signal',a.evaluate('copied'))
 g.get_by_text('Create answer',exact=True).click()
 g.wait_for_timeout(3800)
 a.fill('#signal',g.evaluate('copied'));tap('Finish')
 a.wait_for_timeout(3000);print('ICE',a.evaluate('JSON.parse(copied).sdp.split("candidate:").length'),g.evaluate('JSON.parse(copied).sdp.split("candidate:").length'));print('paired',a.inner_text('#answer'),g.inner_text('#answer'))
 tap('Send');g.get_by_role('button',name='Accept file',exact=True).click();g.wait_for_function("!document.getElementById('peerSave').disabled");print(g.inner_text('#answer'))
 g.get_by_text('Save received file',exact=True).click();g.wait_for_timeout(200);assert g.evaluate("window.file==='VGViemE='")
 for id in ['walkie_talkie','wifi_call','music_group','ip_camera','device_control']:
  for page in (a,g):page.evaluate("window.copied='';openTool('%s')"%id)
  tap('Create offer')
  for i in range(50):
   if a.evaluate('!!window.copied'):break
   a.wait_for_timeout(100)
  g.fill('#signal',a.evaluate('copied'))
  g.get_by_text('Create answer',exact=True).click()
  for i in range(50):
   if g.evaluate('!!window.copied'):break
   g.wait_for_timeout(100)
  a.fill('#signal',g.evaluate('copied'));tap('Finish')
  a.wait_for_timeout(1200)
  print(id,a.inner_text('#answer'),g.inner_text('#answer'),g.evaluate("document.querySelector('video').srcObject?.getTracks().map(t=>t.kind)"))
 b.close()
