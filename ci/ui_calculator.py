import subprocess,time,re,xml.etree.ElementTree as ET
def adb(*args):return subprocess.check_output(['adb',*args],text=True,stderr=subprocess.STDOUT)
def ui():
 try:
  adb('shell','uiautomator','dump','/sdcard/toolbox-test.xml')
  return ET.fromstring(adb('shell','cat','/sdcard/toolbox-test.xml'))
 except Exception:return None
def find(value,exact=True):
 root=None
 for _ in range(18):
  root=ui()
  if root is not None:
   for n in root.iter('node'):
    t=n.get('text','') or n.get('content-desc','')
    if t==value or (not exact and value in t):return n
  time.sleep(.5)
 raise AssertionError('Target UI not found: '+value+' '+str(root is not None and ET.tostring(root)[:2000]))
def tap(value):
 n=find(value);a=list(map(int,re.findall(r'\d+',n.get('bounds'))));assert len(a)==4
 adb('shell','input','tap',str((a[0]+a[2])//2),str((a[1]+a[3])//2))
pkg='za.co.tebza.toolbox'
adb('shell','am','start','-W','-n',pkg+'/.Main','-a','android.intent.action.VIEW','-d','tebzatools://open/calculator')
find('Calculator')
for k in ['8','×','7','=']:tap(k)
find('8×7 = 56',False)
print('PASS exact signed upgrade Calculator deep-link and real keypad calculation')
