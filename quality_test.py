"""Actual utility entry-point regression: deterministic input, route continuity, lifecycle, export."""
import os,struct,base64
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream','--autoplay-policy=no-user-gesture-required'])
 a=b.new_page(viewport={'width':360,'height':800},permissions=['camera','microphone'])
 errors=[];a.on('pageerror',lambda e:errors.append(str(e)))
 a.add_init_script("""window.exports=[];window.nativeCalls=[];window.counters='1000,1000';window.contexts=[];window.Native={read(n){nativeCalls.push(['read',n])},enterTool(){},enabled(){return false},dark(){return false},action(op,arg){nativeCalls.push([op,arg])},info(id){return id==='network_speed'?counters:'Ready'},exportFile(name,type,b){exports.push({name,type,b})}};
 const C=AudioContext;window.AudioContext=class extends C{constructor(...args){super(...args);contexts.push(this)}};""")
 a.goto(Path('assets/index.html').resolve().as_uri());a.set_default_timeout(10000)
 def open_tool(n):a.evaluate("id=>openTool(id)",n)
 def answer():return a.locator('#answer').inner_text()
 def tap(name):a.get_by_role('button',name=name,exact=True).click()
 def setinputs(vals):
  for k,v in enumerate(vals):a.locator('#body input').nth(k).fill(str(v))
 def wait_for(fn):a.wait_for_function(fn)
 # Actual in-app search and tile for calculator.
 a.fill('#query','calculator');a.locator('[data-id=calculator]').click();f=a.locator('#val')
 f.fill('2*(3+4)');f.press('Enter');assert answer()=='2*(3+4) = 14'
 f.fill('200*15%');tap('=');assert answer()=='200*15% = 30'
 f.fill('1/0');tap('=');assert answer()=='Check expression'
 assert a.evaluate('JSON.parse(localStorage.sums).length')==2
 tap('C');assert f.input_value()=='' and answer()=='Ready'
 tap('8');tap('×');tap('7');tap('=');assert answer()=='8×7 = 56'
 tap('2');assert f.input_value()=='2' # new entry after completed result
 a.evaluate('home()');open_tool('calculator');assert a.locator('#calcLog button').count()==4;tap('Clear history');assert a.locator('#calcLog button').count()==0
 for name,vals,expected in [('percentage_change',[-20,10],'150'),('slope',[-2,4],'-50'),('compound_growth',[100,-10,2],'81'),('savings_goal',[100,150,0],'0'),('parallel_resistance',[0,0],'0'),('unit_price',[100,0],'Check values'),('ohms_law',[100,0],'Check values'),('compare_prices',[10,0,20,2],'Check values')]:
  open_tool(name);setinputs(vals);assert expected in answer(),(name,answer())
 open_tool('word_count');assert '0 words' in answer();a.fill('#text','one two\nthree');a.wait_for_function("()=>document.querySelector('#answer').textContent.includes('3 words')");tap('Clear');assert '0 words' in answer()
 open_tool('statistics');a.fill('#text',' , , ');tap('Update');assert answer()=='Invalid input'
 open_tool('day_counter');assert answer()=='0 days';a.fill('#start','2024-02-28');a.fill('#end','2024-03-01');assert answer()=='2 days'
 # Countdown starts from chosen duration, pauses in background, resumes, resets correctly.
 open_tool('countdown_timer');a.fill('#secs','7');assert answer().startswith('00:00:07');tap('Start');a.wait_for_timeout(250);tap('Pause');paused=answer();a.wait_for_timeout(300);assert answer()==paused;tap('Resume');a.wait_for_timeout(180);a.evaluate('setToolForeground(false)');paused=answer();a.wait_for_timeout(300);assert answer()==paused;a.evaluate('setToolForeground(true)');assert a.get_by_role('button',name='Resume',exact=True).is_visible();tap('Reset');assert answer().startswith('00:00:07')
 open_tool('stopwatch');tap('Start');a.wait_for_timeout(150);tap('Lap');assert 'Lap 1' in a.locator('#detail').inner_text();a.evaluate('setToolForeground(false)');paused=answer();a.wait_for_timeout(200);assert answer()==paused;a.evaluate('setToolForeground(true)');tap('Reset');assert answer().startswith('00:00:00')
 # GPS: do not bridge stop, poor accuracy or background gaps; export segment identity.
 open_tool('path_tracker');a.evaluate('positionUpdate(-25,28,3,0,null);positionUpdate(-25.0001,28,3,0,null)')
 d=a.evaluate('live.distance');assert 10<d<12
 tap('Stop GPS');a.evaluate('positionUpdate(-25.01,28,3,0,null)');assert a.evaluate('live.distance')==d
 tap('Start / retry GPS');a.evaluate('positionUpdate(-25.02,28,3,0,null)');assert a.evaluate('live.distance')==d
 a.evaluate('positionUpdate(-25.030,28,80,0,null);positionUpdate(-25.04,28,3,0,null)');assert a.evaluate('live.distance')==d
 a.evaluate('setToolForeground(false);positionUpdate(-25.05,28,3,0,null);setToolForeground(true);positionUpdate(-25.06,28,3,0,null)');assert a.evaluate('live.distance')==d
 assert a.evaluate('live.path.map(p=>p[2])')==[1,1,2,3,4]
 tap('Export CSV');wait_for("()=>exports.some(e=>e.name==='track.csv')");csv=base64.b64decode(a.evaluate("exports.find(e=>e.name==='track.csv').b")).decode();assert 'segment,accuracy_m' in csv
 open_tool('network_speed');assert 'Measuring' in answer();a.evaluate("counters='2500,4000'");a.wait_for_timeout(1150);assert 'Mbps down' in answer() and not answer().startswith('-')
 a.evaluate("counters='-1,-1'");a.wait_for_timeout(1150);assert answer()=='Traffic counters unavailable'
 a.evaluate("counters='2000,3000'");a.wait_for_timeout(1150);assert 'Measuring' in answer()
 a.evaluate("counters='100,100'");a.wait_for_timeout(1150);assert 'Measuring' in answer()
 # Sound tools release playback resource on Stop/background; audio trim output is valid.
 open_tool('tone_generator');tap('Play');assert a.evaluate("contexts.some(c=>c.state!=='closed')");tap('Stop');wait_for("()=>contexts.every(c=>c.state==='closed')")
 open_tool('metronome');tap('Play');a.evaluate('setToolForeground(false)');wait_for("()=>contexts.every(c=>c.state==='closed')");a.evaluate('setToolForeground(true)')
 data=b'\0\0'*8000;wav=b'RIFF'+struct.pack('<I',36+len(data))+b'WAVEfmt '+struct.pack('<IHHIIHH',16,1,1,8000,16000,2,16)+b'data'+struct.pack('<I',len(data))+data
 open_tool('audio_editor');a.set_input_files('#song',{'name':'sample.wav','mimeType':'audio/wav','buffer':wav});a.fill('#a','0');a.fill('#b','0.5');tap('Export mono WAV')
 wait_for("()=>exports.some(e=>e.name==='trim.wav')");trim=base64.b64decode(a.evaluate("exports.find(e=>e.name==='trim.wav').b"));assert trim[:4]==b'RIFF' and trim[8:12]==b'WAVE'
 wait_for("()=>contexts.every(c=>c.state==='closed')")
 # Lock and unlock the same synthetic content. No data shared outside the tool.
 open_tool('file_locker');a.set_input_files('#source',{'name':'sample.txt','mimeType':'text/plain','buffer':b'private synthetic example'});a.fill('#password','long test passphrase')
 tap('Lock copy');wait_for("()=>exports.some(e=>e.name==='sample.txt.tbx')");locked=base64.b64decode(a.evaluate("exports.find(e=>e.name==='sample.txt.tbx').b"))
 a.set_input_files('#source',{'name':'sample.txt.tbx','mimeType':'application/octet-stream','buffer':locked});tap('Unlock copy');wait_for("()=>exports.some(e=>e.name==='sample.txt')");assert base64.b64decode(a.evaluate("exports.find(e=>e.name==='sample.txt').b"))==b'private synthetic example'
 # PDF rejects malformed range and successfully extracts a single page.
 doc=a.evaluate("""async()=>{if(!window.PDFLib)await loadLib('pdf-lib.min');let p=await PDFLib.PDFDocument.create();p.addPage([100,100]);p.addPage([100,100]);let data=await p.save();return btoa(String.fromCharCode(...data))}""")
 open_tool('pdf_editor');a.set_input_files('#docs',{'name':'sample.pdf','mimeType':'application/pdf','buffer':base64.b64decode(doc)});a.fill('#pages','1.2-2');tap('Export PDF');a.wait_for_function("()=>document.querySelector('#answer').textContent==='Could not complete'")
 a.fill('#pages','2');tap('Export PDF');wait_for("()=>exports.some(e=>e.name==='pages.pdf')");assert a.evaluate("""async()=>{let d=Uint8Array.from(atob(exports.find(e=>e.name==='pages.pdf').b),c=>c.charCodeAt(0)),p=await PDFLib.PDFDocument.load(d);return p.getPageCount()===1}""")
 assert not errors, errors
 print('PASS Calculator typed/percentage/persisted history, signed formulas and invalid divisors, text/date, timer/stopwatch pause/reset, GPS segmentation/CSV, traffic counters, audio lifecycle/trim WAV, encryption roundtrip, PDF range.')
 b.close()
