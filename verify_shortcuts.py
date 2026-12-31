import os,subprocess,zipfile,re,hashlib,json
from pathlib import Path
B=Path(os.getenv('BUILD_TOOLS','../sdk/android-15'))
apk='out/TebzaToolbox.apk'
def dump(command,*args):
 return subprocess.check_output([B/command,'dump',*args],text=True)
resources=dump('aapt2','resources',apk)
xml=dump('aapt','xmltree',apk,'res/xml/shortcuts.xml')
manifest=dump('aapt','xmltree',apk,'AndroidManifest.xml')
assert 'android.app.shortcuts' in manifest
entries={k:(typ,n,v) for k,typ,n,v in re.findall(r'resource (0x[0-9a-f]+) (drawable|string)/tool_(\w+)\n +(.+)',resources)}
catalog={t['id']:t['name'] for t in json.loads(subprocess.check_output(['node','-e',"console.log(JSON.stringify(require('./assets/tools').tools))"]))}
seen=set();names=set();art=set();urls=set()
with zipfile.ZipFile(apk) as z:
 for row in xml.split('E: shortcut (')[1:]:
  def attr(k):return re.search('android:'+k+r'\(\w+\)=@?"?([^"\s]+)',row).group(1)
  i=attr('shortcutId')
  assert i not in seen and i in catalog and '0xffffffff' in row and row.count('E: intent (')==1
  assert attr('targetPackage')=='za.co.tebza.toolbox' and attr('targetClass')==('za.co.tebza.toolbox.SmartSelectActivity' if i=='select_text_on_screen' else 'za.co.tebza.toolbox.WhatsAppCleanerActivity' if i=='whatsapp_storage_cleaner' else 'za.co.tebza.toolbox.Main')
  assert attr('action')=='android.intent.action.VIEW' and attr('data')=='tebzatools://open/'+i
  assert attr('shortcutShortLabel')==attr('shortcutLongLabel')
  typ,n,v=entries[attr('shortcutShortLabel')]
  assert typ=='string' and n==i and v=='() "'+catalog[i]+'"',(n,v,catalog[i])
  typ,n,v=entries[attr('icon')]
  assert typ=='drawable' and n==i
  png=z.read(v.split('(file) ')[1].split(' type')[0])
  assert png.startswith(b'\x89PNG')
  art.add(hashlib.sha256(png).digest());seen.add(i);names.add(' '.join(catalog[i].lower().split()));urls.add(attr('data'))
 print('IDs, names, icons, routes:',len(seen),len(names),len(art),len(urls))
 assert seen==catalog.keys() and len(names)==len(art)==len(urls)==190
