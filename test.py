from playwright.sync_api import sync_playwright
from pathlib import Path
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=__import__('os').environ.get('CHROME','/usr/bin/chromium'),args=['--no-sandbox'])
 page=b.new_page(viewport={'width':360,'height':740})
 errors=[]
 page.on('pageerror',lambda e: errors.append(str(e)))
 page.goto(Path('assets/index.html').resolve().as_uri())
 result=page.evaluate("""()=>{
 let fails=[]
 for(let t of tools){
 openTool(t.id)
 if(current.id!==t.id||document.querySelector("h1").textContent!==t.name)throw Error(t.id)
 let d=t.definition
 if(t.category==='Everyday'){
 [...document.querySelectorAll('#body button')].find(b=>b.textContent==='Try an example').click()
 }else if(Array.isArray(d)){
 let inputs=[...document.querySelectorAll('#body input')]
 inputs.forEach((e,i)=>e.value=t.id==='break_even'?[100,5,2][i]:3)
 $('body').oninput()
 }else if(typeof d==='function'){
 $('text').value=t.id==='base64_decode'?'SGVsbG8=':'1234';$('run').click()
 }else if(typeof d==='number'){
 if(d>0)sample(d,4,3,8,3)
 if(d===-1)notice('simulated')
 }
 if(/invalid|waiting|check values|enter all/i.test($('answer').innerText)||document.documentElement.scrollWidth>360)fails.push([t.id,$('answer').innerText])
 }
 home();return [tools.length,fails]
}""")
 print(result)
 assert result==[190,[]]
 for q in ['Smart Select','Select Text']:
  page.fill('#query',q)
  assert page.locator('[data-id=select_text_on_screen]').count()==1
 page.fill('#query','metal detector')
 page.locator('[data-id="magnetic_field"]').click()
 page.click('#save');page.click('#back')
 page.reload();page.get_by_text('★ Saved',exact=True).click()
 assert page.locator('[data-id]').count()==1
 assert not errors,errors
 b.close()
