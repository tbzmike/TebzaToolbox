package za.co.tebza.toolbox;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.content.Intent;
import android.os.Bundle;
import android.os.Parcelable;
import android.widget.Toast;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Deliberately no background observation, capture or reading of node text. */
public final class SmartSelectService extends AccessibilityService {
 static volatile SmartSelectService connected;
 interface Result {void done(Bitmap image,String problem);}
 private final Handler main=new Handler(Looper.getMainLooper());
 private long serial;
 private boolean busy=false;
 private LiveSelectOverlay overlay; private Target liveTarget; private boolean liveTextMonitoring,liveTextDirty; private LiveOcrSelection liveOcr; private long textRequest,lastTextCheck;
 private final Runnable checkLive=()->verifyLiveSource();
 @Override public void onServiceConnected() {
  super.onServiceConnected();
  AccessibilityServiceInfo info=getServiceInfo();if(info!=null){info.eventTypes=0;setServiceInfo(info);}
  connected=this;SmartSelectActivity.recordNativeConnection(this);
 }
 @Override public void onAccessibilityEvent(AccessibilityEvent e) {
  // Only react to a window inventory change during the explicit live overlay.
  // Never read event text or source nodes here.
  if(overlay!=null&&e!=null&&liveTextMonitoring&&liveTarget!=null&&(e.getEventType()==AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED||e.getEventType()==AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED)&&e.getWindowId()==liveTarget.id){
   liveTextDirty=true;return;
  }
  if(overlay!=null&&e!=null&&e.getEventType()==AccessibilityEvent.TYPE_WINDOWS_CHANGED){
   main.removeCallbacks(checkLive);main.postDelayed(checkLive,220);
  }
 }
 @Override public void onInterrupt() {cancel();}
 @Override public boolean onUnbind(android.content.Intent i){cancel();if(connected==this)connected=null;return super.onUnbind(i);}
 @Override public void onDestroy(){cancel();if(connected==this)connected=null;super.onDestroy();}
 private void windowEvents(boolean pending){windowEvents(pending,false);}
 private void windowEvents(boolean pending,boolean text){
  liveTextMonitoring=pending&&text;if(!liveTextMonitoring)liveTextDirty=false;
  // During an explicit request only, ask Android to refresh its interactive
  // window inventory on transitions. Events themselves are never inspected.
  try{AccessibilityServiceInfo info=getServiceInfo();if(info!=null){
   int desired=pending?AccessibilityEvent.TYPE_WINDOWS_CHANGED|(text?(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED|AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED):0):0;
   if(info.eventTypes!=desired){info.eventTypes=desired;setServiceInfo(info);}
  }}catch(RuntimeException ignored){}
 }
 void cancel(){if(liveOcr!=null){liveOcr.close();liveOcr=null;}serial++;textRequest++;busy=false;main.removeCallbacksAndMessages(null);if(overlay!=null){overlay.close(false);overlay=null;}liveTarget=null;windowEvents(false);}
 private void notifyUser(String detail){Toast.makeText(this,detail,Toast.LENGTH_LONG).show();}
 void beginLive(){
  if(Build.VERSION.SDK_INT<30||getSystemService(KeyguardManager.class).isKeyguardLocked()){notifyUser("Unlock your phone and try Smart Select again.");return;}
  cancel();long token=++serial;windowEvents(true);
  main.postDelayed(()->discoverLive(token,SystemClock.uptimeMillis()+3500,null),350);
 }
 private void discoverLive(long token,long limit,Target first){
  if(serial!=token)return;
  try{
   if(getSystemService(KeyguardManager.class).isKeyguardLocked()||SystemClock.uptimeMillis()>=limit){cancel();notifyUser("No stable visible app. Open Smart Select from the desired screen.");return;}
   if(Build.VERSION.SDK_INT>=33)clearCache();
   Target t=target(false);
   if(t==null){main.postDelayed(()->discoverLive(token,limit,first),200);return;}
   if(first==null){main.postDelayed(()->discoverLive(token,limit,t),140);return;}
   if(!first.same(t)){cancel();notifyUser("The source window changed. Open Smart Select again.");return;}
   liveTarget=t;
   overlay=new LiveSelectOverlay(this,new LiveSelectOverlay.Action(){
    @Override public void dismissed(){cancel();}
    @Override public void requestLiveText(LiveSelectOverlay.TextReady ready){prepareLiveText(ready);}
    @Override public void endLiveText(){textRequest++;if(liveOcr!=null){liveOcr.close();liveOcr=null;}windowEvents(true);}
    @Override public void requestOpticalText(LiveSelectOverlay.TextReady ready){prepareOpticalText(ready);}
    @Override public void verifyLiveText(LiveTextIndex selection,java.util.function.Consumer<Boolean> ready){
     try{
      if(!liveTextMonitoring||liveTarget==null||!liveTarget.same(target(false))||getSystemService(KeyguardManager.class).isKeyguardLocked()){ready.accept(false);return;}
      if(selection.optical){verifyOptical(selection,ready);return;}
      if(!liveTextDirty){ready.accept(true);return;}
      // A live animation or unrelated semantic update must not destroy
      // the visible handles. Recheck only on explicit Copy/Share.
      long wait=Math.max(0,350-(SystemClock.uptimeMillis()-lastTextCheck));
      long marker=textRequest;
      main.postDelayed(()->{if(textRequest==marker&&overlay!=null)prepareLiveText((fresh,problem)->ready.accept(selection.selectionMatches(fresh)));else ready.accept(false);},wait);
     }catch(RuntimeException e){ready.accept(false);}
    }
    @Override public void selected(SmartSelectShape shape,boolean wantText){
     Target expected=liveTarget;
     // The overlay is already removed before any screen frame is requested.
     overlay=null;liveTarget=null;main.removeCallbacks(checkLive);
     requestExpected(expected,(bitmap,error)->{
      if(bitmap==null){notifyUser(error==null?"Capture unavailable.":error);return;}
      try{
       // An explicit OCR choice stays OCR; never fall back to the old text-result extraction UI.
       Bitmap chosen=shape.crop(bitmap,expected.bounds);
       SmartSelectActivity.showSelection(SmartSelectService.this,chosen,wantText);
      }catch(Exception ex){notifyUser(ex.getMessage()==null?"Selection unavailable.":ex.getMessage());}
      finally{bitmap.recycle();}
     });
    }
   });
   overlay.show();
  }catch(Exception e){cancel();notifyUser("Live selection unavailable. Try Android screen sharing or reopen Smart Select.");}
 }
 private void prepareLiveText(LiveSelectOverlay.TextReady ready){prepareLiveText(ready,true);}
 private void prepareLiveText(LiveSelectOverlay.TextReady ready,boolean allowIntervalRetry){
  if(Build.VERSION.SDK_INT<34){ready.ready(null,"Live character bounds require Android 14+. Draw a region, then tap Text for offline OCR.");return;}
  final Target expected=liveTarget;final long token=serial,request=++textRequest;final LiveSelectOverlay ui=overlay;
  if(expected==null||ui==null||getSystemService(KeyguardManager.class).isKeyguardLocked()){ready.ready(null,"Original app unavailable.");return;}
  final java.util.concurrent.atomic.AtomicBoolean finished=new java.util.concurrent.atomic.AtomicBoolean();
  // Only when Text is explicitly invoked: Android checks whether the
  // source window permits capture. No preview or persisted frame; the
  // temporary buffer is discarded before reading native accessible text.
  Runnable timeout=()->{if(serial==token&&request==textRequest&&overlay==ui&&finished.compareAndSet(false,true))ready.ready(null,"Android text check timed out. Draw a region for OCR if allowed.");};
  main.postDelayed(timeout,5000);
  try{
   if(!expected.same(target(false))){main.removeCallbacks(timeout);ready.ready(null,"The source window changed.");return;}
   takeScreenshotOfWindow(expected.id,getMainExecutor(),new TakeScreenshotCallback(){
    @Override public void onFailure(int error){
     main.removeCallbacks(timeout);
     if(serial==token&&request==textRequest&&overlay==ui&&finished.compareAndSet(false,true)){
      if(error==ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT&&allowIntervalRetry){main.postDelayed(()->{if(serial==token&&request==textRequest&&overlay==ui)prepareLiveText(ready,false);},450);return;}
      ready.ready(null,error==ERROR_TAKE_SCREENSHOT_SECURE_WINDOW?"This app protects its screen. No text or image capture.":"Android text check unavailable. Draw a region for OCR if allowed.");
     }
    }
    @Override public void onSuccess(ScreenshotResult result){
     main.removeCallbacks(timeout);
     try(HardwareBuffer buffer=result.getHardwareBuffer()){
      if(serial!=token||request!=textRequest||overlay!=ui||!finished.compareAndSet(false,true))return;
      Bitmap hardware=Bitmap.wrapHardwareBuffer(buffer,result.getColorSpace());if(hardware==null){ready.ready(null,"No accessible source frame.");return;}
      Bitmap check=null;
      try{check=hardware.copy(Bitmap.Config.ARGB_8888,false);if(check==null||blank(check)){ready.ready(null,"This app protects its screen. No text or image capture.");return;}}
      finally{hardware.recycle();if(check!=null)check.recycle();}
      if(!expected.same(target(false))||getSystemService(KeyguardManager.class).isKeyguardLocked()){ready.ready(null,"Source changed. Reopen Smart Select.");return;}
      lastTextCheck=SystemClock.uptimeMillis();LiveTextIndex index=null;
      // A valid non-protected source may expose no native nodes, or a provider may
      // replace its nodes during a browser render. That is an availability problem,
      // not a reason to abandon direct live text selection. Never invent glyphs.
      try{index=indexText(expected);}catch(RuntimeException unavailable){}
      if(!expected.same(target(false))||getSystemService(KeyguardManager.class).isKeyguardLocked()){ready.ready(null,"Source changed. Reopen Smart Select.");return;}
      if(index==null)index=new LiveTextIndex(java.util.Collections.emptyList());
      if(serial==token&&request==textRequest&&overlay==ui){liveTextDirty=false;windowEvents(true,true);ready.ready(index,null);}
     }catch(Exception e){if(serial==token&&request==textRequest&&overlay==ui)ready.ready(null,"Native text unavailable. Draw a region for offline OCR.");}
    }
   });
  }catch(Exception e){main.removeCallbacks(timeout);if(finished.compareAndSet(false,true))ready.ready(null,"Android did not allow live text.");}
 }
 private static final class TextRun {final RectF box;final int id;final List<LiveTextIndex.Unit> units;TextRun(RectF b,int n,List<LiveTextIndex.Unit> u){box=b;id=n;units=u;}}
 private LiveTextIndex indexText(Target expected){
  if(Build.VERSION.SDK_INT<34||!expected.same(target(false)))return null;
  List<AccessibilityWindowInfo> windows=getWindows();AccessibilityNodeInfo source=null;ArrayList<TextRun> runs=new ArrayList<>();ArrayList<RectF> coarse=new ArrayList<>();int count=0;
  try{
   for(AccessibilityWindowInfo w:windows)if(w.getId()==expected.id){source=w.getRoot();break;}
   if(source==null)return null;
   ArrayDeque<AccessibilityNodeInfo> stack=new ArrayDeque<>();stack.push(source);source=null;int visited=0,id=0;
   try{
    while(!stack.isEmpty()&&count<12000){
     AccessibilityNodeInfo n=stack.pop();
     try{
      if(++visited>2500)break;
      if(!n.isVisibleToUser()||n.isPassword()||n.isAccessibilityDataSensitive())continue;
      Rect box=new Rect();n.getBoundsInScreen(box);Rect visible=new Rect(box);
      if(box.isEmpty()||!visible.intersect(expected.bounds))continue;
      // WebView/Chromium can expose visually rendered page content without getText() at all.
      // Do not trust contentDescription as visible character geometry. The user may explicitly tap this region for offline OCR.
      CharSequence kind=n.getClassName();if(kind!=null&&kind.toString().contains("WebView"))coarse.add(new RectF(visible));
      CharSequence raw=n.getText();
      if(raw!=null&&raw.length()>0&&raw.length()<=5000){
       String value=raw.toString();int run=++id;ArrayList<LiveTextIndex.Unit> units=new ArrayList<>();
       Bundle args=new Bundle();args.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX,0);args.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH,value.length());
       Parcelable[] locations=null;boolean missingVisible=false;
       if(n.refreshWithExtraData(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY,args)){CharSequence refreshed=n.getText();if(refreshed!=null&&value.equals(refreshed.toString()))locations=n.getExtras().getParcelableArray(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY);}
       if(locations!=null&&locations.length==value.length()){
        android.icu.text.BreakIterator graphemes=android.icu.text.BreakIterator.getCharacterInstance();graphemes.setText(value);
        for(int ix=graphemes.first(),end=graphemes.next();end!=android.icu.text.BreakIterator.DONE;ix=end,end=graphemes.next()){
         int chars=end-ix;RectF glyph=null;
         for(int k=0;k<chars&&ix+k<locations.length;k++)if(locations[ix+k] instanceof RectF){
          RectF r=new RectF((RectF)locations[ix+k]);if(r.isEmpty()||!r.intersect(new RectF(visible)))continue;
          if(glyph==null)glyph=r;else glyph.union(r);
         }
         if(glyph!=null)units.add(new LiveTextIndex.Unit(value.substring(ix,ix+chars),glyph,run,false));
         else if(Character.isWhitespace(value.codePointAt(ix)))units.add(new LiveTextIndex.Unit(value.substring(ix,ix+chars),new RectF(),run,false));
         else {missingVisible=true;if(!units.isEmpty()&&!units.get(units.size()-1).bounds.isEmpty())units.add(new LiveTextIndex.Unit(" ",new RectF(),run,false));} // Never retain unknown geometry as precise text.
        }
       }
       if(!missingVisible&&LiveTextIndex.precise(units)){runs.add(new TextRun(new RectF(visible),run,units));count+=units.size();continue;}
       // A paragraph-size or repeated rectangle is not letter geometry.
       // Keep only its anonymous bounds for the explicit OCR fallback; allow descendants to supply real geometry.
       if(!value.trim().isEmpty()&&!n.isEditable())coarse.add(new RectF(visible));
      }
      for(int j=0;j<n.getChildCount();j++){AccessibilityNodeInfo ch=n.getChild(j);if(ch!=null)stack.push(ch);}
     }finally{n.recycle();}
    }
   }finally{while(!stack.isEmpty())stack.pop().recycle();}
  }finally{if(source!=null)source.recycle();for(AccessibilityWindowInfo w:windows)w.recycle();}
  if(!expected.same(target(false)))return null;
  runs.sort((a,b)->Float.compare(a.box.top,b.box.top)==0?Float.compare(a.box.left,b.box.left):Float.compare(a.box.top,b.box.top));
  ArrayList<LiveTextIndex.Unit> flat=new ArrayList<>();for(TextRun r:runs)flat.addAll(r.units);
  return flat.isEmpty()&&coarse.isEmpty()?null:new LiveTextIndex(flat,coarse,false);
 }
 // Explicit local OCR fallback: secure Android source screenshot only, no alternate capture.
 private void prepareOpticalText(LiveSelectOverlay.TextReady ready){
  if(Build.VERSION.SDK_INT<34||overlay==null||liveTarget==null){ready.ready(null,"Precise live OCR unavailable; draw a region.");return;}
  final long serialCheck=serial,request=++textRequest;final LiveSelectOverlay ui=overlay;final Target expected=liveTarget;
  if(liveOcr!=null){liveOcr.close();liveOcr=null;}
  opticalFrame(expected,serialCheck,request,(bitmap,error)->{
   if(bitmap==null){ready.ready(null,error);return;}
   if(serial!=serialCheck||textRequest!=request||overlay!=ui){bitmap.recycle();return;}
   liveOcr=new LiveOcrSelection(SmartSelectService.this,ui.root,expected.bounds,bitmap,(index,problem)->{
    if(serial!=serialCheck||request!=textRequest||overlay!=ui)return;
    liveOcr=null;if(index!=null&&expected.same(target(false))&&!getSystemService(KeyguardManager.class).isKeyguardLocked()){liveTextDirty=false;windowEvents(true,true);ready.ready(index,null);}
    else ready.ready(null,problem==null?"Source changed or text geometry unavailable.":problem);
   });liveOcr.start();
  });
 }
 private void verifyOptical(LiveTextIndex selection,java.util.function.Consumer<Boolean> ready){
  final long token=serial,request=textRequest; final Target expected=liveTarget;
  long wait=Math.max(0,350-(SystemClock.uptimeMillis()-lastTextCheck));
  main.postDelayed(()->opticalFrame(expected,token,request,(bitmap,error)->{
   if(bitmap==null){ready.accept(false);return;}
   try{ready.accept(serial==token&&textRequest==request&&expected.same(target(false))&&selection.pixelsMatch(bitmap,expected.bounds));}finally{bitmap.recycle();}
  }),wait);
 }
 private void opticalFrame(Target expected,long token,long request,Result out){
  // Respect Android screenshot spacing. Only a user-initiated tap/copy invokes this;
  // there is deliberately no periodic screen capture or capture with the overlay closed.
  long delay=Math.max(0,450-(SystemClock.uptimeMillis()-lastTextCheck));
  main.postDelayed(()->opticalFrameAttempt(expected,token,request,out,true),delay);
 }
 private void opticalFrameAttempt(Target expected,long token,long request,Result out,boolean allowIntervalRetry){
  if(expected==null||serial!=token||request!=textRequest||overlay==null||getSystemService(KeyguardManager.class).isKeyguardLocked()){out.done(null,"Source unavailable.");return;}
  final java.util.concurrent.atomic.AtomicBoolean finished=new java.util.concurrent.atomic.AtomicBoolean();
  Result deliver=(b,e)->{if(finished.compareAndSet(false,true)&&serial==token&&request==textRequest)out.done(b,e);else if(b!=null)b.recycle();};
  main.postDelayed(()->deliver.done(null,"Live OCR source check timed out."),5000);
  try{
   Target before=target();if(!expected.same(before)||!before.sensitive.isEmpty()){deliver.done(null,"Source changed or contains sensitive fields; live OCR unavailable.");return;}
   takeScreenshotOfWindow(expected.id,getMainExecutor(),new TakeScreenshotCallback(){
    public void onFailure(int error){if(serial==token&&request==textRequest){
     if(error==ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT&&allowIntervalRetry&&finished.compareAndSet(false,true)){
      main.postDelayed(()->opticalFrameAttempt(expected,token,request,out,false),450);return;
     }
     deliver.done(null,error==ERROR_TAKE_SCREENSHOT_SECURE_WINDOW?"This app protects its screen. No text or image capture.":"Android did not allow live OCR. Try another visible word.");
    }}
    public void onSuccess(ScreenshotResult result){
     Bitmap b=null;
     try(HardwareBuffer buffer=result.getHardwareBuffer()){
      if(serial!=token||request!=textRequest||overlay==null)return;
      Target after=target();if(!expected.same(after)||!after.sensitive.isEmpty()||getSystemService(KeyguardManager.class).isKeyguardLocked()){deliver.done(null,"Source changed or contains sensitive fields; live OCR unavailable.");return;}
      Bitmap hardware=Bitmap.wrapHardwareBuffer(buffer,result.getColorSpace());if(hardware==null){deliver.done(null,"No source frame.");return;}
      try{b=hardware.copy(Bitmap.Config.ARGB_8888,false);}finally{hardware.recycle();}
      if(b==null||b.getWidth()!=expected.bounds.width()||b.getHeight()!=expected.bounds.height()||blank(b)){deliver.done(null,"This app protects its screen or its source geometry is unavailable.");return;}
      lastTextCheck=SystemClock.uptimeMillis();Bitmap accepted=b;b=null;deliver.done(accepted,null);
     }catch(Exception e){if(serial==token&&request==textRequest)deliver.done(null,"Live OCR source unavailable.");}
     finally{if(b!=null)b.recycle();}
    }
   });
  }catch(Exception e){deliver.done(null,"Live OCR not allowed.");}
 }
 private void verifyLiveSource(){
  if(overlay==null||liveTarget==null)return;
  try{
   Target t=target(false);
   if(t==null){main.removeCallbacks(checkLive);main.postDelayed(()->{
    if(overlay!=null&&(liveTarget==null||!liveTarget.same(target(false)))){cancel();notifyUser("Source changed. Smart Select closed.");}
   },500);return;}
   if(!liveTarget.same(t)){cancel();notifyUser("Source changed. Smart Select closed.");}
  }catch(RuntimeException e){cancel();}
 }
 private static final class Target {
  int id,layer; String pkg; Rect bounds; ArrayList<Rect> sensitive=new ArrayList<>();
  Target(int i,int l,String p,Rect b){id=i;layer=l;pkg=p;bounds=b;}
  boolean same(Target other){return other!=null&&id==other.id&&pkg.equals(other.pkg)&&bounds.equals(other.bounds);}
 }
 private Target target(){return target(true);}
 private Target target(boolean sensitivities) {
  List<AccessibilityWindowInfo> windows=getWindows(); Target best=null;
  AccessibilityNodeInfo bestRoot=null;
  try{
   for(AccessibilityWindowInfo window:windows) {
    AccessibilityNodeInfo root=null;
    try {
     if(window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)continue;
     if(Build.VERSION.SDK_INT>=33&&window.getDisplayId()!=Display.DEFAULT_DISPLAY)continue;
     root=window.getRoot();if(root==null)continue;
     CharSequence pkg=root.getPackageName();
     if(pkg==null||pkg.toString().equals(getPackageName())||pkg.toString().equals("za.co.edgeswitch.sidebar")||pkg.toString().equals("com.android.systemui"))continue;
     Rect b=new Rect();window.getBoundsInScreen(b);
     if(b.isEmpty()||(best!=null&&window.getLayer()<=best.layer))continue;
     if(bestRoot!=null)bestRoot.recycle();
     best=new Target(window.getId(),window.getLayer(),pkg.toString(),b);bestRoot=root;root=null;
    }finally{if(root!=null)root.recycle();}
   }
   if(bestRoot==null)return null;
   if(!sensitivities)return best;
   // Inspect ONLY visible bounds / sensitivity flags in this one selected window.
   // Never read text, content descriptions, hints, input values or other windows.
   ArrayDeque<AccessibilityNodeInfo> stack=new ArrayDeque<>();
   stack.push(bestRoot);bestRoot=null;int visited=0;
   try {
    while(!stack.isEmpty()){
     AccessibilityNodeInfo node=stack.pop();
     try {
      if(++visited>3500)throw new IllegalStateException("Screen too complex to check sensitive fields.");
      if(node.isVisibleToUser()&&(node.isPassword()||(Build.VERSION.SDK_INT>=34&&node.isAccessibilityDataSensitive()))){
       Rect mask=new Rect();node.getBoundsInScreen(mask);if(!mask.isEmpty())best.sensitive.add(mask);
       continue;
      }
      int n=node.getChildCount();for(int k=0;k<n;k++){AccessibilityNodeInfo child=node.getChild(k);if(child!=null)stack.push(child);}
     }finally{node.recycle();}
    }
   }finally{while(!stack.isEmpty())stack.pop().recycle();}
   return best;
  }finally{if(bestRoot!=null)bestRoot.recycle();for(AccessibilityWindowInfo window:windows)window.recycle();}
 }
 void request(Result out){requestExpected(null,out);}
 private void requestExpected(Target expected,Result out){
  if(Build.VERSION.SDK_INT<30){out.done(null,"Accessibility capture needs Android 11 or newer.");return;}
  if(getSystemService(KeyguardManager.class).isKeyguardLocked()){out.done(null,"Unlock your phone first.");return;}
  if(busy){out.done(null,"A selection is already in progress.");return;}
  long token=++serial;busy=true;windowEvents(true);
  // After thaw, a connected AccessibilityService can briefly have no
  // accessible application window. Wait only within this user-initiated
  // request; never collect screen events or retry the screenshot itself.
  long discoverUntil=SystemClock.uptimeMillis()+3000;
  main.postDelayed(()->discover(token,discoverUntil,expected,out),220);
  main.postDelayed(()->{if(serial==token&&busy){cancel();out.done(null,"The screenshot timed out.");}},5500);
 }
 private void fail(long token,Result out,String reason){
  if(serial!=token)return;cancel();out.done(null,reason);
 }
 private void discover(long token,long discoverUntil,Target first,Result out){
  if(serial!=token||!busy)return;
  try {
   if(getSystemService(KeyguardManager.class).isKeyguardLocked()){fail(token,out,"Unlock your phone first.");return;}
   if(SystemClock.uptimeMillis()>=discoverUntil){fail(token,out,"No stable visible app window found. Return to your app and open the shortcut again, or use Android screen sharing.");return;}
   // Clear only this service's Accessibility cache on a pending explicit request.
   // A just-rebound connection may otherwise reuse the pre-gateway window list.
   if(Build.VERSION.SDK_INT>=33)clearCache();
   Target current=target();
   if(current==null){main.postDelayed(()->discover(token,discoverUntil,first,out),250);return;}
   if(first==null){main.postDelayed(()->discover(token,discoverUntil,current,out),160);return;}
   if(!first.same(current)){fail(token,out,"The source window changed; try again.");return;}
   // Reuse safety masks from both observations; never substitute another
   // app or take more than one Android screenshot in the same session.
   current.sensitive.addAll(first.sensitive);
   capture(token,current,out);
  }catch(Exception e){fail(token,out,e.getMessage()==null?"Screen capture unavailable.":e.getMessage());}
 }
 private void capture(long token,Target target,Result out){
  if(serial!=token||!busy)return;
  try {
    TakeScreenshotCallback cb=new TakeScreenshotCallback(){
     @Override public void onFailure(int error){
      if(serial!=token)return;fail(token,out,error==ERROR_TAKE_SCREENSHOT_SECURE_WINDOW?"This app protects its screen. Smart Select cannot capture it.":"Android refused the screenshot ("+error+"). Try again from the visible app.");
     }
     @Override public void onSuccess(ScreenshotResult result){
      Bitmap software=null;
      try(HardwareBuffer buffer=result.getHardwareBuffer()){
       if(serial!=token)return;
       Bitmap hardware=Bitmap.wrapHardwareBuffer(buffer,result.getColorSpace());
       if(hardware==null)throw new IllegalStateException("No image received");
       try{software=hardware.copy(Bitmap.Config.ARGB_8888,true);}finally{hardware.recycle();}
       if(software==null)throw new IllegalStateException("Not enough memory");
       if(Build.VERSION.SDK_INT<34){
        Rect visible=new Rect(target.bounds);
        if(!visible.intersect(0,0,software.getWidth(),software.getHeight()))throw new IllegalStateException("App window moved");
        Bitmap cut=Bitmap.createBitmap(software,visible.left,visible.top,visible.width(),visible.height());
        if(cut!=software){software.recycle();software=cut;}
        target.bounds.set(visible);
       }
       // Re-check the app identity and sensitivity masks after the one shot.
       Target after=target();
       if(!target.same(after))throw new IllegalStateException("The source window changed; try again.");
       target.sensitive.addAll(after.sensitive);
       if(!target.sensitive.isEmpty()){
        // If screenshot geometry differs, fail closed; never reveal an uncertain mask.
        if(!software.isMutable()){Bitmap mutable=software.copy(Bitmap.Config.ARGB_8888,true);software.recycle();software=mutable;if(software==null)throw new IllegalStateException("Not enough memory");}
        if(software.getWidth()!=target.bounds.width()||software.getHeight()!=target.bounds.height())throw new IllegalStateException("Sensitive fields could not be safely excluded.");
        Canvas canvas=new Canvas(software);Paint redaction=new Paint();redaction.setColor(Color.BLACK);
        for(Rect r:target.sensitive){Rect m=new Rect(r);m.inset(-4,-4);m.offset(-target.bounds.left,-target.bounds.top);canvas.drawRect(m,redaction);}
       }
       if(blank(software))throw new IllegalStateException("Blank or protected screen. Smart Select will not try to bypass it.");
       if(serial!=token){software.recycle();return;}
       cancel();Bitmap accepted=software;software=null;out.done(accepted,null);
      }catch(Exception e){fail(token,out,e.getMessage()==null?"Screenshot unavailable.":e.getMessage());}
      finally{if(software!=null)software.recycle();}
     }
    };
    if(Build.VERSION.SDK_INT>=34)takeScreenshotOfWindow(target.id,getMainExecutor(),cb);
    else takeScreenshot(Display.DEFAULT_DISPLAY,getMainExecutor(),cb);
   }catch(Exception e){fail(token,out,e.getMessage()==null?"Screen capture unavailable.":e.getMessage());}
 }
 static boolean blank(Bitmap b){
  // Reject all-black / nearly black protected pixels (ordinary dark themes
  // still have bright text/artwork). Sampling bounded to 33×33 pixels.
  for(int y=0;y<33;y++)for(int x=0;x<33;x++){
   int c=b.getPixel(x*(b.getWidth()-1)/32,y*(b.getHeight()-1)/32);
   if(Color.red(c)>18||Color.green(c)>18||Color.blue(c)>18)return false;
  }return true;
 }
}
