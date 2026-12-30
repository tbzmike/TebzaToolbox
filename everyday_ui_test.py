"""Real Toolbox entry, all Everyday modes & examples, local history, export, themes and layout."""
from playwright.sync_api import sync_playwright
from pathlib import Path
import os,base64,csv,io
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ.get('CHROME','/usr/bin/chromium'),args=['--no-sandbox'])
 a=b.new_page(viewport={'width':360,'height':740})
 errs=[];a.on('pageerror',lambda e:errs.append(str(e)))
 a.add_init_script("""window.savedFiles=[];window.copies=[];window.Native={read(){},enterTool(){},enabled(){return false},toggle(){return true},dark(){return false},copy(x){copies.push(x)},exportFile(name,type,b){savedFiles.push({name,type,b})}}""")
 a.goto(Path('assets/index.html').resolve().as_uri());a.set_default_timeout(5000)
 ids=a.evaluate("Object.keys(Everyday.schema)")
 a.get_by_role('button',name='Categories and more').click();a.get_by_role('button',name='Everyday',exact=True).click()
 assert a.locator('[data-id]').count()==31
 a.locator('[data-id=percentage]').click();assert a.locator('h1').inner_text()=='Percentage'
 n=0
 for width,height,theme in [(360,740,'Light'),(320,680,'Dark'),(740,360,'Dark')]:
  a.set_viewport_size({'width':width,'height':height})
  a.evaluate("(theme)=>{localStorage.theme=theme;themeChange()}",theme)
  for id in ids:
   a.evaluate("id=>openTool(id)",id)
   modes=a.evaluate("id=>Object.keys(Everyday.schema[id].modes)",id)
   for mode in modes:
    if len(modes)>1:a.select_option('#ed-mode',mode)
    a.get_by_role('button',name='Try an example',exact=True).click()
    val=a.locator('#answer').inner_text();assert val not in ('Enter all values','Check values'),(id,mode,val,a.locator('#detail').inner_text())
    assert a.locator('.ed-metric').count()>=2
    assert a.evaluate("document.documentElement.scrollWidth<=innerWidth+1"),(width,id,mode,a.evaluate('document.documentElement.scrollWidth'))
    assert a.locator('.ed-save').is_enabled(),(id,mode)
    assert a.locator('#body input, #body select').count()>0
    n+=1
 # Purpose-fit interactions exercised in actual modes
 a.set_viewport_size({'width':360,'height':740});a.evaluate("localStorage.theme='Light';themeChange();openTool('discount')")
 a.select_option('#ed-mode','stack');a.fill('#ed-price','100');a.fill('#ed-pct','20');a.fill('#ed-second','10');a.fill('#ed-qty','2')
 assert a.locator('#answer').inner_text().replace(',','.')=='R144.00'
 a.select_option('#ed-currency','USD');assert a.locator('#answer').inner_text().replace(',','.')=='USD 144.00'
 a.get_by_role('button',name='Save calculation',exact=True).click()
 assert a.locator('summary').filter(has_text='Saved calculations (1)').count()==1
 a.fill('#ed-price','200');assert a.locator('#answer').inner_text().replace(',','.')=='USD 288.00'
 a.evaluate("home();openTool('discount')");assert a.locator('#ed-price').input_value()=='200' and a.locator('#ed-mode').input_value()=='stack'
 a.locator('.ed-history summary').click();a.locator('.ed-record-main').click();assert a.locator('#ed-price').input_value()=='100'
 a.get_by_role('button',name='Copy',exact=True).click();assert 'USD 144.00' in a.evaluate('copies.at(-1)').replace(',','.') and 'Effective discount' in a.evaluate('copies.at(-1)')
 a.get_by_role('button',name='Clear inputs',exact=True).click();assert a.locator('#answer').inner_text()=='Enter all values'
 a.fill('#ed-price','100');a.fill('#ed-pct','101');a.fill('#ed-second','5');assert a.locator('#answer').inner_text()=='Check values'
 a.evaluate("openTool('compare_prices')");a.get_by_role('button',name='Try an example',exact=True).click()
 assert a.locator('#caption').text_content()=='Pack B is cheaper'
 a.select_option('#ed-ub','L');assert a.locator('#answer').inner_text()=='Check values'
 a.evaluate("openTool('loan_payment')");a.select_option('#ed-currency','ZAR');a.fill('#ed-principal','12000');a.fill('#ed-rate','10');a.fill('#ed-months','24');a.fill('#ed-extra','0')
 assert a.locator('tbody tr').count()==12;a.get_by_role('button',name='Show all 24 rows').click();assert a.locator('tbody tr').count()==24
 a.get_by_role('button',name='Export CSV',exact=True).click();a.wait_for_function("()=>savedFiles.some(f=>f.name==='loan-amortization.csv')")
 doc=a.evaluate("savedFiles.find(f=>f.name==='loan-amortization.csv').b");table=list(csv.reader(io.StringIO(base64.b64decode(doc).decode())))
 assert table[0]==['Month','Payment','Principal','Interest','Balance'];assert len(table)==25;assert table[-1][-1].replace(',','.')=='R0.00'
 a.fill('#ed-extra','800');assert a.locator('tbody tr').count()<12
 assert not errs,errs
 print('PASS '+str(n)+' real entry/mode/theme layouts; 31 routes; draft restore, currency switch, history, copy, validation, normalized units, loan rows and CSV')
 b.close()
