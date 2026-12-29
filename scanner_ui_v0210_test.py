"""Actual browser entry points with an offline local HTTP origin matching Android's asset origin."""
import os, threading, http.server, functools, pathlib, io
from PIL import Image,ImageDraw,ImageFont
from playwright.sync_api import sync_playwright
root=pathlib.Path('assets').resolve()
handler=functools.partial(http.server.SimpleHTTPRequestHandler,directory=str(root))
server=http.server.ThreadingHTTPServer(('127.0.0.1',0),handler)
threading.Thread(target=server.serve_forever,daemon=True).start()
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox','--use-fake-ui-for-media-stream','--use-fake-device-for-media-stream'])
 a=b.new_page(viewport={'width':360,'height':740},permissions=['camera'])
 errors=[];a.on('pageerror',lambda e:errors.append(str(e)))
 a.add_init_script("window.savedFiles=[];window.Native={read(){},enterTool(){},enabled(){return false},dark(){return false},action(){},copy(t){window.copied=t},exportFile(n,t,b){savedFiles.push({n,t,b})}}")
 a.goto('http://127.0.0.1:'+str(server.server_port)+'/index.html')
 a.set_default_timeout(30000)
 def open_tool(id):a.evaluate('id=>{home();openTool(id)}',id)
 open_tool('step_counter')
 a.evaluate('sample(19,100,0,0,3);sample(19,110,0,0,3)')
 assert '7.0 m' in a.locator('#stepStats').inner_text()
 a.locator('#hold').click();a.evaluate('sample(19,120,0,0,3)');a.locator('#hold').click();a.evaluate('sample(19,145,0,0,3);sample(19,150,0,0,3)')
 assert '10.5 m' in a.locator('#stepStats').inner_text()
 a.locator('#stepStride').fill('80');assert '12.0 m' in a.locator('#stepStats').inner_text()
 a.locator('#reset').click();assert '0.0 m' in a.locator('#stepStats').inner_text()
 open_tool('paint');c=a.locator('#body canvas');r=c.bounding_box();a.mouse.click(r['x']+r['width']/2,r['y']+r['height']/2)
 pix=lambda:a.evaluate("()=>Array.from(document.querySelector('#body canvas').getContext('2d').getImageData(400,450,1,1).data)")
 assert pix()[:3]!=[255]*3
 a.get_by_role('button',name='Undo',exact=True).click();assert pix()[:3]==[255]*3
 a.get_by_role('button',name='Redo',exact=True).click();assert pix()[:3]!=[255]*3
 a.get_by_role('button',name='Eraser off',exact=True).click();a.mouse.click(r['x']+r['width']/2,r['y']+r['height']/2);assert pix()[:3]==[255]*3
 print('PASS step distance/hold/reset and drawing undo/redo/eraser')
 open_tool('qr_generator');a.fill('#qrtext','Tebza Toolbox QR test');a.get_by_role('button',name='Create QR',exact=True).click()
 a.locator('#qr img').wait_for();qr=a.locator('#qr img').get_attribute('src')
 import base64
 open_tool('qr_scanner');a.set_input_files('#scanImport',{'name':'qr.gif','mimeType':'image/gif','buffer':base64.b64decode(qr.split(',')[1])})
 try:a.wait_for_function("()=>$('answer').textContent.includes('Tebza Toolbox QR test')",timeout=12000)
 except Exception:
  print("QR failure",a.locator('#answer').inner_text(),a.locator('#detail').inner_text(),a.evaluate("()=>({w:document.querySelector('#body canvas').width,h:document.querySelector('#body canvas').height,jsQR:typeof jsQR,errors:window.errors})"),flush=True);raise
 print('PASS real QR generator to imported QR decode')
 im=Image.new('RGB',(1000,700),'white');d=ImageDraw.Draw(im);font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',64)
 d.text((60,120),'Tebza Toolbox',fill='black',font=font);d.text((60,250),'Document Test',fill='black',font=font)
 f=io.BytesIO();im.save(f,'PNG');img=f.getvalue()
 open_tool('text_scanner');a.set_input_files('#scanImport',{'name':'text.png','mimeType':'image/png','buffer':img})
 a.wait_for_function("()=>$('answer').textContent.includes('Document Test')",timeout=90000)
 print('PASS actual local OCR from gallery')
 open_tool('camera_scanner');a.set_input_files('#docGalleryInput',{'name':'text.png','mimeType':'image/png','buffer':img})
 a.wait_for_function("()=>!$('docReset').hidden&&!$('docReset').disabled");a.locator('#docReset').click()
 a.wait_for_function("()=>!$('docReadText').hidden&&!$('docReadText').disabled")
 a.locator('#docReadText').click();a.wait_for_function("()=>document.querySelector('.docTextDialog textarea')?.value.includes('Document Test')",timeout=90000)
 a.locator('.docTextDialog').get_by_role('button',name='Copy',exact=True).click();assert 'Document Test' in a.evaluate('copied')
 a.locator('.docTextDialog').get_by_role('button',name='Close',exact=True).click()
 assert a.locator('#docSave').is_visible()
 print('PASS scanner local OCR review/copy and retained image export')
 assert not errors,errors;b.close()
server.shutdown()
