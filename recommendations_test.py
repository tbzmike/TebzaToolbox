"""Local browser interaction and native bridge allowlist contract regression."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import os, re
main=Path('Main.java').read_text()
block=main.split('void openRecommendation(String id){',1)[1].split('@JavascriptInterface',1)[0]
urls=dict(re.findall(r'if\("([^"]+)"\.equals\(id\)\)url="([^"]+)";',block))
assert urls=={
  'edgeswitch':'https://github.com/tbzmike/edgeswitch/releases/latest',
  'tebza_ir':'https://github.com/tbzmike/PulseIR/releases/latest',
  'smart_s_launcher':'https://github.com/tbzmike/smart-s-launcher/releases/latest'
}
assert 'else return;' in block and 'new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url))' in block
assert 'Intent.CATEGORY_BROWSABLE' in block and '!active||isFinishing()' in block
assert 'window.moreAppsOpen?home()' in main
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ.get('CHROME','/usr/bin/chromium'),args=['--no-sandbox'])
 page=b.new_page(viewport={'width':320,'height':720})
 errors=[];requests=[];page.on('pageerror',lambda e:errors.append(str(e)))
 page.on('request',lambda r:requests.append(r.url))
 page.add_init_script("window.opened=[];window.reads=[];window.Native={read(v){reads.push(v)},enabled(){return false},openRecommendation(id){opened.push(id)},dark(){return false}}")
 page.goto(Path('assets/index.html').resolve().as_uri())
 page.get_by_role('button',name='Categories and more').click()
 assert page.get_by_role('button',name='More apps by Tebza',exact=True).is_visible()
 before=set(requests)
 page.get_by_role('button',name='More apps by Tebza',exact=True).click()
 assert page.get_by_role('heading',name='More apps by Tebza').is_visible()
 assert page.locator('[data-recommendation]').count()==3
 assert page.locator('body').inner_text().count('LinkDrop')==0
 assert page.evaluate('current===null&&window.moreAppsOpen&&reads.at(-1)===0')
 assert page.evaluate('opened.length===0')
 assert set(requests)==before
 for key,name in [('edgeswitch','EdgeSwitch'),('tebza_ir','Tebza IR'),('smart_s_launcher','Smart S Launcher')]:
  card=page.locator('[data-recommendation="'+key+'"]')
  assert name in card.inner_text()
  card.click()
 assert page.evaluate('opened')==['edgeswitch','tebza_ir','smart_s_launcher']
 assert set(requests)==before
 for w in (300,320,360,412,720):
  page.set_viewport_size({'width':w,'height':720})
  for theme in ('Light','Dark'):
   page.evaluate("p=>{localStorage.theme=p;themeChange()}",theme)
   assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
   assert page.locator('.more-app-card').count()==3
 page.click('#back')
 assert page.locator('#query').is_visible() and not page.evaluate('window.moreAppsOpen')
 page.fill('#query','compass')
 page.locator('[data-id=compass]').click()
 assert page.get_by_role('heading',name='Compass',exact=True).is_visible()
 assert page.evaluate('current.id==="compass"')
 page.click('#back')
 assert page.get_by_role('button',name='Categories and more').is_visible()
 assert not errors,errors
 b.close()
print('All three recommendation cards, explicit bridge calls, home/back, no page requests, responsive themes and compass regression passed')
