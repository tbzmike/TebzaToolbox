"""UI acceptance plus independent PDF raster comparisons using synthetic files."""
import base64, pathlib, os, io, math
from PIL import Image
import fitz
from playwright.sync_api import sync_playwright
def render(b64):
    with fitz.open(stream=base64.b64decode(b64),filetype='pdf') as d:
        p=d[0].get_pixmap(matrix=fitz.Matrix(2,2),alpha=False)
        return 'data:image/png;base64,'+base64.b64encode(p.tobytes('png')).decode()
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream'])
    a=b.new_page(viewport={'width':360,'height':740})
    errors=[];a.on('pageerror',lambda e:errors.append(str(e)))
    a.expose_function('renderPdfFixture',render)
    a.add_init_script("""window.exports=[];window.Native={read(){},enterTool(){},enabled(){return false},dark(){return false},action(){},copy(t){window.copied=t},exportFile(n,t,b){exports.push({n,t,b})},previewPdf(id,b){renderPdfFixture(b).then(uri=>window.pdfPreviewResult?.(id,uri,''))}};
    localStorage.notes='Legacy note text';localStorage.list=JSON.stringify([['Old incomplete',false],['Old complete',true]]);""")
    a.goto(pathlib.Path('assets/index.html').resolve().as_uri());a.set_default_timeout(15000)
    def open_tool(id):a.evaluate('id=>openTool(id)',id)
    def tap(t):a.get_by_role('button',name=t,exact=True).click()
    def exported(n):
        a.wait_for_function("(n)=>exports.some(x=>x.n===n)",arg=n)
        return base64.b64decode(a.evaluate("n=>exports.filter(x=>x.n===n).at(-1).b",n))
    open_tool('notes');assert a.input_value('#entry')=='Legacy note text'
    a.fill('#dailyTitle','Personal note');a.fill('#entry','A fresh note');tap('+ New');a.fill('#dailyTitle','Second note');a.fill('#entry','Another draft');tap('Export')
    assert 'Another draft' in exported('notes.txt').decode()
    open_tool('notes');assert a.input_value('#entry')=='Another draft'
    a.select_option('#dailyList',index=0);assert a.input_value('#entry')=='A fresh note' and a.input_value('#dailyTitle')=='Personal note'
    assert a.evaluate('localStorage.notes')=='Legacy note text'
    open_tool('checklist');assert a.locator('#dailyTasks .task').count()==2
    a.fill('#entry','Fresh item');tap('Add item');tap('☐ Fresh item');tap('Clear done');assert a.locator('#dailyTasks .task').count()==1
    tap('Undo');assert a.locator('#dailyTasks .task').count()==3
    a.get_by_role('button',name='Edit item 3',exact=True).click();a.get_by_role('textbox',name='Edit item name').fill('Edited item');a.locator('.dailyTask').nth(2).get_by_role('button',name='Save',exact=True).click()
    tap('Show: all');assert a.locator('#dailyTasks .task').count()==1
    tap('Export');assert '[x] Edited item' in exported('checklist.txt').decode()
    open_tool('counter');a.fill('#dailyStep','5');a.dispatch_event('#dailyStep','change');tap('+ 5');tap('+ 5');tap('− 5');tap('Undo');assert a.locator('#dailyCount').inner_text()=='10'
    tap('+ New');tap('+ 1');open_tool('counter');assert a.locator('#dailyCount').inner_text()=='1'
    a.select_option('#dailyList',index=0);assert a.locator('#dailyCount').inner_text()=='10'
    open_tool('countdown_timer');tap('5 min');assert a.input_value('#secs')=='300'
    open_tool('stopwatch');tap('Start');a.wait_for_timeout(150);tap('Lap');tap('Pause');tap('Export laps');assert b'Lap 1' in exported('laps.txt')
    print('PASS Daily legacy migration, independent saved workspaces, edited/filtered checklist, completion undo, count step and undo, timers/lap export')
    # Create independently authored PDF with text, crop and existing rotation.
    f=fitz.open();p=f.new_page(width=300,height=400);p.insert_text((45,65),'ORIGINAL PAGE A',fontsize=12);p.set_cropbox(fitz.Rect(20,30,280,370));p.set_rotation(90)
    p2=f.new_page(width=300,height=400);p2.insert_text((45,65),'ORIGINAL PAGE B',fontsize=12)
    data=f.tobytes();f.close()
    open_tool('pdf_editor');a.set_input_files('#docs',{'name':'fixture.pdf','mimeType':'application/pdf','buffer':data})
    tap('Inspect pages');a.get_by_role('button',name='Preview page 1',exact=True).click();a.wait_for_selector('#pdfTools')
    assert a.evaluate("()=>$('pdfCanvas').width>$('pdfCanvas').height")
    c=a.locator('#pdfCanvas')
    def stroke(x,y,x2,y2):
        c.scroll_into_view_if_needed();r=c.bounding_box();a.mouse.move(r['x']+r['width']*x,r['y']+r['height']*y);a.mouse.down();a.mouse.move(r['x']+r['width']*x2,r['y']+r['height']*y2,steps=5);a.mouse.up()
    stroke(.25,.5,.65,.5)
    tap('Undo');tap('Redo')
    tap('Highlight');stroke(.20,.65,.65,.78)
    tap('Text');a.fill('#pdfText','Approved sample');stroke(.22,.88,.22,.88)
    # Rotate after annotation, preview must retain marks on the same source page.
    a.get_by_role('button',name='rotate page 1',exact=True).click();a.wait_for_selector('#pdfTools')
    assert a.evaluate("()=>$('pdfCanvas').width<$('pdfCanvas').height")
    assert '3 marks' in a.get_by_role('button',name='Preview page 1',exact=True).inner_text()
    a.get_by_role('button',name='up page 2',exact=True).click();tap('Export PDF')
    d=fitz.open(stream=exported('pages.pdf'),filetype='pdf');assert len(d)==2 and 'ORIGINAL PAGE B' in d[0].get_text() and 'ORIGINAL PAGE A' in d[1].get_text() and 'Approved sample' in d[1].get_text()
    assert d[1].rotation==180
    # Pen used blue #2347d4. Independent image renderer must see the drawn line,
    # located near x=.5 at y=.45 after clockwise visual rotation.
    pix=d[1].get_pixmap(matrix=fitz.Matrix(2,2),alpha=False);im=Image.frombytes('RGB',(pix.width,pix.height),pix.samples)
    blue=[(x,y) for y in range(pix.height) for x in range(pix.width) if (lambda rgb:rgb[2]>140 and rgb[2]-rgb[0]>65)(im.getpixel((x,y)))]
    assert len(blue)>20
    # Vertical stroke's interior is independent of rotated text and source.
    assert sum(abs(x/pix.width-.5)<.03 and .28<y/pix.height<.60 for x,y in blue)>50
    d.close()
    # Explicit background pause does not lose edits.
    a.evaluate('setToolForeground(false);setToolForeground(true)');assert '3 marks' in a.get_by_role('button',name='Preview page 2',exact=True).inner_text()
    print('PASS independent PDF render, crop/rotation-aware blue pen, highlight, text, undo/redo, retained source text, reordered output and resumed edits')
    assert not errors, errors
    b.close()
