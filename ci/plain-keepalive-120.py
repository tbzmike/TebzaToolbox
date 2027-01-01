#!/usr/bin/env python3
# Disposable-emulator normal interaction test. No Instrumentation or
# UiAutomation is connected during any actual scoped service/capture launch.
import os, subprocess, sys, time, re, xml.etree.ElementTree as ET
from pathlib import Path
ADB=os.getenv("ADB","adb")
EV=os.getenv("EV","emulator-5554")
EDGE="za.co.edgeswitch.sidebar"
TOOLBOX="za.co.tebza.toolbox"
SERVICE=TOOLBOX+"/"+TOOLBOX+".SmartSelectService"
SOURCE="za.co.tebza.smartfixture/.Source"
D=Path("diagnostics");D.mkdir(exist_ok=True)
def adb(*args,check=True):
    return subprocess.run([ADB,"-s",EV,*args],check=check,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=50).stdout
def sh(*args):return adb("shell",*args).decode("utf-8",errors="replace")
assert sh("getprop","ro.kernel.qemu").strip()=="1" or sh("getprop","ro.boot.qemu").strip()=="1"
def tree():
    sh("uiautomator","dump","/sdcard/edgeswitch-toolbox-normal.xml")
    raw=adb("exec-out","cat","/sdcard/edgeswitch-toolbox-normal.xml")
    D.joinpath("toolbox-normal-last-ui.xml").write_bytes(raw)
    try:return ET.fromstring(raw)
    except ET.ParseError:return ET.Element("empty")
def txt(n):return (n.get("text","")+" "+n.get("content-desc","")).strip()
def center(n):
    a,b,c,d=map(int,re.findall(r"\d+",n.get("bounds","")))
    assert a<c and b<d,n.attrib
    return (a+c)//2,(b+d)//2
def tap_at(n,settle=1.35):
    # uiautomator dump command returned and its process exited before this
    # deliberate tap. No test automation service stays connected.
    time.sleep(settle)
    x,y=center(n)
    sh("input","tap",str(x),str(y))
def find_exact(label,timeout=25,kind=None):
    deadline=time.monotonic()+timeout
    while time.monotonic()<deadline:
        root=tree()
        for n in root.iter("node"):
            if kind and n.get("class")!=kind:continue
            if label.casefold() in (n.get("text","").casefold(),n.get("content-desc","").casefold()):
                if n.get("enabled","true")=="true":return n
        time.sleep(.35)
    raise AssertionError("Missing exact "+label+" in "+" | ".join(txt(n) for n in root.iter("node") if txt(n)))
def wait_check(what,fn,timeout=40,interval=.8):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        if fn():return
        time.sleep(interval)
    raise AssertionError(what)
def auth_names():
    out=set()
    for item in sh("settings","get","secure","enabled_accessibility_services").strip().split(":"):
        if "/" not in item:continue
        pkg,c=item.split("/",1)
        if c.startswith("."):c=pkg+c
        out.add(pkg+"/"+c)
    return out
def frozen():return "package:"+TOOLBOX in sh("pm","list","packages","-d").splitlines()
def recovered():
    if SERVICE not in auth_names():return False
    x=sh("dumpsys","accessibility")
    # Only the selected actual service; native service dump may indent/list
    # it in one of the Bound services lines on Android14/16.
    for i,line in enumerate(x.splitlines()):
        if "Bound services" in line and SERVICE in (line+" ".join(x.splitlines()[i+1:i+5])):return True
    return False
def exact_row(label,timeout=30):
    deadline=time.monotonic()+timeout
    while time.monotonic()<deadline:
        root=tree();parents={child:par for par in root.iter() for child in par}
        for node in root.iter("node"):
            if node.get("text","").casefold()!=label.casefold() or node.get("class")=="android.widget.EditText":continue
            # The app owner detail proves this is the Toolbox publisher row,
            # not a different calculator or the search field.
            a=node
            for _ in range(5):
                if a is None:break
                group=" ".join(txt(n) for n in a.iter("node"))
                if "App shortcut · Tebza Toolbox" in group and len(list(a.iter("node")))<24:return node
                a=parents.get(a)
        time.sleep(.35)
    raise AssertionError("Missing exact Toolbox publisher row "+label+" in "+" | ".join(txt(n) for n in root.iter("node") if txt(n)))
def open_panel():
    sh("am","start","-W","-a",EDGE+".action.OPEN_SEARCH","-n",EDGE+"/.OpenSearchActivity")
    wait_check("EdgeSwitch actual panel search field not visible",lambda:any(n.get("class")=="android.widget.EditText" and n.get("package")==EDGE for n in tree().iter("node")),18,.4)
def search(q):
    root=tree();edit=next((n for n in root.iter("node") if n.get("class")=="android.widget.EditText" and n.get("package")==EDGE),None)
    if edit is None:raise AssertionError("EdgeSwitch search not visible")
    tap_at(edit)
    sh("input","keycombination","113","29");time.sleep(.2)
    if q:sh("input","text",q.replace(" ","%s"))
    else:sh("input","keyevent","KEYCODE_DEL")
    time.sleep(.6)
def source():
    sh("am","start","-W","-n",SOURCE,"--ez","secure","false")
    find_exact("TEBZA TEST\nSCREEN TEXT")
    # Wait for the source to be the only visible non-Edge task before opening.
    time.sleep(1.5)
def wait_target():
    # .16 finishes its transparent entry before opening the live overlay.
    # Native window state and actual resumed source, not a preview Activity,
    # prove that the overlay is operating on the original visible app.
    wait_check("Actual scoped native authorization missing",lambda:SERVICE in auth_names(),45)
    def exact():
        window=sh("dumpsys","window","windows")
        tasks=sh("dumpsys","activity","activities")
        return "Smart Select live screen" in window and bool(re.search(r"(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.smartfixture",tasks))
    wait_check("Actual source did not resume beneath live Toolbox overlay",exact,45)
    print("PASS: actual original source resumed beneath live overlay, authorization restored",flush=True)
    # No UIAutomation between click and live capture/region action.
def diag():
    for cmd,name in [(["dumpsys","accessibility"],"accessibility"),(["dumpsys","window","windows"],"windows"),(["dumpsys","activity","activities"],"tasks"),(["logcat","-d"],"logcat"),(["dumpsys","alarm"],"alarm"),(["dumpsys","power"],"power"),(["dumpsys","activity","services",EDGE],"services")]:
        try:D.joinpath("toolbox-normal-"+name+".txt").write_text(sh(*cmd))
        except Exception:pass
# Plain selection: no automatic revoke, no matching rule, restart opted in.
# Baseline diagnostics record what actually happens rather than assuming
# authorization and process connection are the same.
phase=os.environ.get("KEEP_PHASE","shortcut")
assert phase in ("main","shortcut","recents")
def bound():
    x=sh("dumpsys","accessibility")
    for line in x.splitlines():
        if "Bound services" in line and (SERVICE in line or "Toolbox Smart Select" in line):return True
    return False
def freeze_real():
    sh("am","start","-W","-a",EDGE+".action.FREEZE_ALL","-n",EDGE+"/.FreezerShortcutEntryActivity")
    find_exact("Tebza Toolbox\n"+TOOLBOX)
    tap_at(find_exact("Freeze 1"))
    wait_check("Actual manual freezer did not disable Toolbox",frozen,55)
    print("PLAIN REAL FROZEN",flush=True)
def timeline(label):
    start=time.monotonic();records=[]
    for delay in (0,1,3,6,12,20,30):
        time.sleep(max(0,start+delay-time.monotonic()))
        tasks=sh("dumpsys","activity","activities")
        windows=sh("dumpsys","window","windows")
        rec={"elapsed":round(time.monotonic()-start,2),"authorized":SERVICE in auth_names(),"global":sh("settings","get","secure","accessibility_enabled").strip()=="1","bound":bound(),"frozen":frozen(),"overlay":"Smart Select live screen" in windows,
             "toolbox_setup":bool(re.search(r"(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.toolbox.*SmartSelectActivity",tasks))}
        records.append(rec)
        print(label+" "+str(rec),flush=True)
    import json
    D.joinpath("plain-"+label+".json").write_text(json.dumps(records,indent=2))
    return records
def start_persistent():
    sh("input","keyevent","KEYCODE_HOME");time.sleep(.8)
    sh("am","start","-W","-a",EDGE+".action.START_SIDEBAR","-n",EDGE+"/.StartSidebarActivity")
    wait_check("Persistent sidebar missing",lambda:EDGE+"/.SidebarService" in sh("dumpsys","activity","services",EDGE),30)
    sh("input","keyevent","KEYCODE_HOME");time.sleep(1)
try:
    wait_check("Initial consent absent",lambda:SERVICE in auth_names(),20)
    wait_check("Initial service not connected",bound,20)
    other=auth_names()-{SERVICE}
    assert other,"Expected another already-authorized synthetic keeper for global safety"
    start_persistent()
    if phase=="recents":
        # Populate actual edge history from a successful normal live launch.
        source();open_panel();search("Select Text");tap_at(exact_row("Smart Select / Select Text"))
        wait_target()
        # Close on source without changing native service; actual toolbar x.
        w,h=map(int,re.findall(r"(\d+)x(\d+)",sh("wm","size"))[-1]);d=int(re.findall(r"(\d+)",sh("wm","density"))[-1])/160
        sh("input","tap",str(round(w/2+42*d)),str(round(114*d)));time.sleep(1.5)
        assert "Smart Select live screen" not in sh("dumpsys","window","windows")
    freeze_real()
    # Report exact native authorization while package is truly disabled.
    for delay in (0,2,5):
        time.sleep(delay);print("REAL FROZEN STATE",frozen(),"auth",SERVICE in auth_names(),"bound",bound(),"global",sh("settings","get","secure","accessibility_enabled").strip(),flush=True)
    assert other.issubset(auth_names()),"Unrelated native authorizations changed during freeze"
    if phase=="main":
        open_panel();search("Calculator");tap_at(exact_row("Calculator"))
        wait_check("Ordinary actual Toolbox Main did not thaw",lambda:not frozen(),40)
        wait_check("Actual Main activity not resumed",lambda:any("topResumedActivity" in x or "mResumedActivity" in x for x in sh("dumpsys","activity","activities").splitlines() if TOOLBOX+"/.Main" in x),20)
    else:
        source();open_panel();search("" if phase=="recents" else "Select Text")
        tap_at(exact_row("Smart Select / Select Text"))
        wait_check("Actual selected shortcut did not thaw",lambda:not frozen(),40)
    records=timeline(phase)
    assert other.issubset(auth_names()),"Unrelated native authorization changed"
    if phase=="main":
        source();open_panel();search("Select Text");tap_at(exact_row("Smart Select / Select Text"))
        records2=timeline("main-followup-shortcut")
    print("PLAIN_DIAGNOSTIC_COMPLETE",phase,flush=True)
except BaseException:
    diag();raise
finally:diag()
