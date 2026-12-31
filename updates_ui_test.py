"""Check the actual Toolbox menu entry and Android manifest contracts; no external page reads."""
import os,xml.etree.ElementTree as ET
from pathlib import Path
from playwright.sync_api import sync_playwright
root=ET.parse('AndroidManifest.xml').getroot(); a='{http://schemas.android.com/apk/res/android}'
assert root.get(a+'versionName')=='0.2.15' and root.get(a+'versionCode')=='17'
perms={e.get(a+'name') for e in root.findall('uses-permission')}
assert {'android.permission.RECEIVE_BOOT_COMPLETED','android.permission.POST_NOTIFICATIONS','android.permission.ACCESS_NETWORK_STATE','android.permission.INTERNET'}<=perms
app=root.find('application');service=next(x for x in app.findall('service') if x.get(a+'name')=='.UpdateWatch')
assert service.get(a+'permission')=='android.permission.BIND_JOB_SERVICE';assert service.get(a+'foregroundServiceType') is None
assert next(x for x in app.findall('activity') if x.get(a+'name')=='.UpdatesActivity').get(a+'exported')=='false'
assert len(app.findall('activity-alias'))==189
watch=Path('UpdateWatch.java').read_text();main=Path('Main.java').read_text()
assert '.setPersisted(true)' in watch and '.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)' in watch and '.setRequiresBatteryNotLow(true)' in watch and '.setPeriodic(PERIOD' in watch and 'TimeUnit.HOURS.toMillis(24)' in watch
assert 'getPendingJob(JOB)!=null' in watch and 's.cancel(JOB)' in watch and 'FLAG_IMMUTABLE' in watch
assert 'UpdateWatch.ensureScheduled(this)' in main and 'POST_NOTIFICATIONS' in main
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ['CHROME'],args=['--no-sandbox'])
 page=b.new_page(viewport={'width':320,'height':720});requests=[];errors=[]
 page.on('request',lambda r:requests.append(r.url));page.on('pageerror',lambda e:errors.append(str(e)))
 page.add_init_script('window.opened=0;window.Native={read(){},enabled(){return false},dark(){return false},openUpdates(){opened++}}')
 page.goto(Path('assets/index.html').resolve().as_uri());before=set(requests)
 page.get_by_role('button',name='Categories and more').click();page.get_by_role('button',name='Check for updates',exact=True).click()
 assert page.evaluate('opened===1') and set(requests)==before and not errors
 assert page.get_by_role('button',name='More apps by Tebza',exact=True).is_visible()
 b.close()
print('Menu and explicit bridge call passed; 189 shortcuts, persisted OS job and permission contracts verified')
