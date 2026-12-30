"""Browser checks for native-share UI handoff and actual two-page WebRTC transfer."""
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from playwright.sync_api import sync_playwright
import os, threading, base64
from pathlib import Path
MOCK=os.getenv('MOCK_PEER')=='1'
MOCK_JS=Path(__file__).with_name('transfer_peer_mock.js').read_text() if MOCK else ''
os.chdir(os.path.join(os.path.dirname(__file__),'assets'))
class Handler(SimpleHTTPRequestHandler):
    def log_message(self,*args): pass
server=ThreadingHTTPServer(('127.0.0.1',0),Handler)
threading.Thread(target=server.serve_forever,daemon=True).start()
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path=os.getenv('CHROME','/usr/bin/chromium'),args=['--no-sandbox','--allow-loopback-in-peer-connection','--disable-features=WebRtcHideLocalIpsWithMdns'])
    context=browser.new_context(viewport={'width':360,'height':800})
    errors=[]
    def page():
        pg=context.new_page()
        pg.on('pageerror',lambda e:errors.append(str(e)))
        if MOCK: pg.add_init_script(MOCK_JS)
        pg.add_init_script("""window.calls=[]; window.received=null; window.copied=''; window.transferState={files:[],knownBytes:0,message:'Ready'};
        window.Native={read(){},enabled(){return false},copy(t){window.copied=t},exportFile(n,m,t){window.received={n,m,t}},transferStatus(){return JSON.stringify(window.transferState)},transferAction(n,arg){window.calls.push([n,arg])}}""")
        pg.goto('http://127.0.0.1:%s/'%server.server_port)
        pg.evaluate("openTool('file_transfer')")
        return pg
    a,g=page(),page()
    def expect(pg,expr):
        for _ in range(200):
            if pg.evaluate(expr): return
            pg.wait_for_timeout(100)
        raise AssertionError((expr,pg.locator('#answer').inner_text(),errors))
    def click(pg,id):pg.locator('#'+id).click(timeout=5000)
    # Check selection and handoff calls and QR generation without impersonating the OS.
    assert a.locator('#transferShare').is_disabled()
    click(a,'transferPick');expect(a,"calls.at(-1)[0]==='pick'")
    a.evaluate("""transferState={files:[{name:'<img src=x onerror=alert(1)>',size:0,type:'text/plain'},{name:'large.bin',size:5e9,type:'application/octet-stream'}],knownBytes:5e9,message:'2 files added'};transferUpdate(transferState)""")
    assert '<img' in a.locator('#transferFiles').inner_text() and a.locator('#transferFiles img').count()==0
    assert a.locator('#transferSummary').inner_text()=='2 files · 5 GB'
    click(a,'transferShare');expect(a,"calls.at(-1)[0]==='share'")
    click(a,'transferBrowserTab');assert a.locator('#transferBrowser').is_disabled()
    click(a,'transferTrust');click(a,'transferBrowser');expect(a,"calls.at(-1)[0]==='browser'")
    a.evaluate("""transferState={...transferState,browserUrl:'http://192.168.1.20:8811/private/',sent:4096,downloads:1};transferUpdate(transferState)""")
    click(a,'transferLinkCopy');expect(a,"copied===transferState.browserUrl")
    click(a,'transferQR');expect(a,"!!document.querySelector('#transferQRBox img')")
    click(a,'transferStopBrowser');expect(a,"calls.at(-1)[0]==='stopBrowser'")
    a.evaluate("transferState={...transferState,browserUrl:''};transferUpdate(transferState)")
    assert a.locator('#transferBrowserLive').is_hidden() and a.locator('#transferQRBox img').count()==0
    # Narrow viewport and dark-theme no horizontal overflow.
    for width in [320,360,412]:
        a.set_viewport_size({'width':width,'height':800})
        for color in ['light','dark']:
            a.emulate_media(color_scheme=color)
            assert a.evaluate('document.body.scrollWidth===innerWidth')
    print('PASS transfer methods UI, multi-file/zero-byte/5GB labels, native bridge handoff, trusted network opt-in, QR/link stop, safe filename rendering and mobile layouts')
    for pg in (a,g):
        pg.evaluate("window.copied=''")
        click(pg,'transferPeer')
    data=b'Tebza' * 10000
    a.set_input_files('#share',{'name':'sample.txt','mimeType':'text/plain','buffer':data})
    click(a,'peerOffer');expect(a,"!!copied&&JSON.parse(copied).type==='offer'")
    g.fill('#signal',a.evaluate('copied'));click(g,'peerAnswer');expect(g,"!!copied&&JSON.parse(copied).type==='answer'")
    a.fill('#signal',g.evaluate('copied'));click(a,'peerFinish');expect(a,"!$('peerSend').disabled")
    click(a,'peerSend');expect(g,"!$('peerIncoming').hidden")
    assert g.locator('#peerSave').is_disabled() # explicit accept; no auto save
    click(g,'peerAccept');expect(g,"!$('peerSave').disabled")
    expect(a,"$('peerStatus').textContent.includes('Recipient verified file')")
    click(g,'peerSave');expect(g,"!!window.received")
    assert base64.b64decode(g.evaluate('received.t'))==data and g.evaluate('received.n')=='sample.txt'
    # Receiver keeps file until discard (cancelling destination picker doesn't destroy data).
    assert g.locator('#peerSave').is_enabled()
    click(g,'peerDiscard');assert g.locator('#peerSave').is_disabled()
    # Cancellation before acceptance leaves no stored received bytes.
    click(a,'peerSend');expect(g,"!$('peerIncoming').hidden")
    click(g,'peerReject');expect(a,"$('peerStatus').textContent.includes('declined')")
    assert g.locator('#peerSave').is_disabled()
    # Reconnect with an empty file, valid size 0, integrity checked.
    click(a,'peerDisconnect');expect(g,"$('peerSend').disabled&&!$('peerOffer').disabled&&/Disconnected|Connection interrupted|Connection lost/.test($('peerStatus').textContent)")
    a.evaluate("window.copied=''");g.evaluate("window.copied='';window.received=null")
    a.set_input_files('#share',{'name':'empty.txt','mimeType':'text/plain','buffer':b''})
    click(a,'peerOffer');expect(a,"!!copied&&JSON.parse(copied).type==='offer'")
    g.fill('#signal',a.evaluate('copied'));click(g,'peerAnswer');expect(g,"!!copied&&JSON.parse(copied).type==='answer'")
    a.fill('#signal',g.evaluate('copied'));click(a,'peerFinish');expect(a,"!$('peerSend').disabled")
    click(a,'peerSend');expect(g,"!$('peerIncoming').hidden")
    click(g,'peerAccept');expect(g,"!$('peerSave').disabled");click(g,'peerSave');expect(g,"!!window.received")
    assert g.evaluate("received.n==='empty.txt'&&received.t===''")
    a.evaluate('setToolForeground(false)');expect(a,"$('peerStatus').textContent.includes('stopped in background')")
    print('PASS '+('simulated transport peer protocol' if MOCK else 'real WebRTC peer data channel')+': pairing, explicit accept/decline, integrity-checked 50 KB and empty file, exact bytes, discard, background stop')
    assert not errors,errors
    browser.close()
server.shutdown()
