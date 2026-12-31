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
 private LiveSelectOverlay overlay; private Target liveTarget; private boolean liveTextMonitoring;
 private final Runnable checkLive=()->verifyLiveSource();
 @Override public void onServiceConnected() {
  super.onServiceConnected();
  AccessibilityServiceInfo info=getServiceInfo();if(info!=null){info.eventTypes=0;setServiceInfo(info);}
  connected=this;
 }
 @Override public void onAccessibilityEvent(AccessibilityEvent e) {
  // Only react to a window inventory change during the explicit live overlay.
  // Never read event text or source nodes here.
  if(overlay!=null&&e!=null&&liveTextMonitoring&&liveTarget!=null&&e.getEventType()==AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED&&e.getWindowId()==liveTarget.id){
   overlay.invalidateLiveText();return;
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
  liveTextMonitoring=pending&&text;
  // During an explicit request only, ask Android to refresh its interactive
  // window inventory on transitions. Events themselves are never inspected.
  try{AccessibilityServiceInfo info=getServiceInfo();if(info!=null){
   int desired=pending?AccessibilityEvent.TYPE_WINDOWS_CHANGED|(text?AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED:0):0;
   if(info.eventTypes!=desired){info.eventTypes=desired;setServiceInfo(info);}
  }}catch(RuntimeException ignored){}
 }
 void cancel(){serial++;busy=false;main.removeCallbacksAndMessages(null);if(overlay!=null){overlay.close(false);overlay=null;}liveTarget=null;windowEvents(false);}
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
    @Override public void endLiveText(){windowEvents(true);}
    @Override public void selected(SmartSelectShape shape,boolean wantText){
     Target expected=liveTarget;
     // The overlay is already removed before any screen frame is requested.
     overlay=null;liveTarget=null;main.removeCallbacks(checkLive);
     requestExpected(expected,(bitmap,error)->{
      if(bitmap==null){notifyUser(error==null?"Capture unavailable.":error);return;}
      try{
       String value=wantText&&Build.VERSION.SDK_INT>=34?liveText(expected,shape):null;
       if(value!=null&&!value.trim().isEmpty()){SmartSelectActivity.showSelection(SmartSelectService.this,null,value,false);return;}
       Bitmap chosen=shape.crop(bitmap,expected.bounds);
       SmartSelectActivity.showSelection(SmartSelectService.this,chosen,null,wantText);
      }catch(Exception ex){notifyUser(ex.getMessage()==null?"Selection unavailable.":ex.getMessage());}
      finally{bitmap.recycle();}
     });
    }
   });
   overlay.show();
  }catch(Exception e){cancel();notifyUser("Live selection unavailable. Try Android screen sharing or reopen Smart Select.");}
 }
 private void prepareLiveText(LiveSelectOverlay.TextReady ready){
  if(Build.VERSION.SDK_INT<34){ready.ready(null,"Live character bounds require Android 14+. Draw a region, then tap Text for offline OCR.");return;}
  final Target expected=liveTarget;final long token=serial;final LiveSelectOverlay ui=overlay;
  if(expected==null||ui==null||getSystemService(KeyguardManager.class).isKeyguardLocked()){ready.ready(null,"Original app unavailable.");return;}
  final java.util.concurrent.atomic.AtomicBoolean finished=new java.util.concurrent.atomic.AtomicBoolean();
  // Only when Text is explicitly invoked: Android checks whether the
  // source window permits capture. No preview or persisted frame; the
  // temporary buffer is discarded before reading native accessible text.
  Runnable timeout=()->{if(serial==token&&overlay==ui&&finished.compareAndSet(false,true))ready.ready(null,"Android text check timed out. Draw a region for OCR if allowed.");};
  main.postDelayed(timeout,5000);
  try{
   if(!expected.same(target(false))){main.removeCallbacks(timeout);ready.ready(null,"The source window changed.");return;}
   takeScreenshotOfWindow(expected.id,getMainExecutor(),new TakeScreenshotCallback(){
    @Override public void onFailure(int error){
     main.removeCallbacks(timeout);
     if(serial==token&&overlay==ui&&finished.compareAndSet(false,true))
      ready.ready(null,error==ERROR_TAKE_SCREENSHOT_SECURE_WINDOW?"This app protects its screen. No text or image capture.":"Android text check unavailable. Draw a region for OCR if allowed.");
    }
    @Override public void onSuccess(ScreenshotResult result){
     main.removeCallbacks(timeout);
     try(HardwareBuffer buffer=result.getHardwareBuffer()){
      if(serial!=token||overlay!=ui||!finished.compareAndSet(false,true))return;
      Bitmap hardware=Bitmap.wrapHardwareBuffer(buffer,result.getColorSpace());if(hardware==null){ready.ready(null,"No accessible source frame.");return;}
      Bitmap check=null;
      try{check=hardware.copy(Bitmap.Config.ARGB_8888,false);if(check==null||blank(check)){ready.ready(null,"This app protects its screen. No text or image capture.");return;}}
      finally{hardware.recycle();if(check!=null)check.recycle();}
      if(!expected.same(target(false))||getSystemService(KeyguardManager.class).isKeyguardLocked()){ready.ready(null,"Source changed. Reopen Smart Select.");return;}
      LiveTextIndex index=indexText(expected);
      if(index==null||index.units.isEmpty()){ready.ready(null,"No native text exposed here. Draw a region, then tap Text for offline OCR.");return;}
      if(serial==token&&overlay==ui){windowEvents(true,true);ready.ready(index,null);}
     }catch(Exception e){if(serial==token&&overlay==ui)ready.ready(null,"Native text unavailable. Draw a region for offline OCR.");}
    }
   });
  }catch(Exception e){main.removeCallbacks(timeout);if(finished.compareAndSet(false,true))ready.ready(null,"Android did not allow live text.");}
 }
 private static final class TextRun {final RectF box;final int id;final List<LiveTextIndex.Unit> units;TextRun(RectF b,int n,List<LiveTextIndex.Unit> u){box=b;id=n;units=u;}}
 private LiveTextIndex indexText(Target expected){
  if(Build.VERSION.SDK_INT<34||!expected.same(target(false)))return null;
  List<AccessibilityWindowInfo> windows=getWindows();AccessibilityNodeInfo source=null;ArrayList<TextRun> runs=new ArrayList<>();int count=0;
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
      CharSequence raw=n.getText();
      if(raw!=null&&raw.length()>0&&raw.length()<=5000){
       String value=raw.toString();int run=++id;ArrayList<LiveTextIndex.Unit> units=new ArrayList<>();
       Bundle args=new Bundle();args.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX,0);args.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH,value.length());
       Parcelable[] locations=null;
       if(n.refreshWithExtraData(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY,args))locations=n.getExtras().getParcelableArray(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY);
       if(locations!=null&&locations.length==value.length()){
        for(int ix=0;ix<value.length();){
         int chars=Character.charCount(value.codePointAt(ix));RectF glyph=null;
         for(int k=0;k<chars&&ix+k<locations.length;k++)if(locations[ix+k] instanceof RectF){
          RectF r=new RectF((RectF)locations[ix+k]);if(r.isEmpty()||!r.intersect(new RectF(visible)))continue;
          if(glyph==null)glyph=r;else glyph.union(r);
         }
         if(glyph!=null)units.add(new LiveTextIndex.Unit(value.substring(ix,ix+chars),glyph,run,false));
         ix+=chars;
        }
       }
       if(units.isEmpty()&&box.equals(visible)&&!n.isScrollable()&&!n.isEditable())units.add(new LiveTextIndex.Unit(value,new RectF(visible),run,true));
       if(!units.isEmpty()){runs.add(new TextRun(new RectF(visible),run,units));count+=units.size();}
       continue;
      }
      for(int j=0;j<n.getChildCount();j++){AccessibilityNodeInfo ch=n.getChild(j);if(ch!=null)stack.push(ch);}
     }finally{n.recycle();}
    }
   }finally{while(!stack.isEmpty())stack.pop().recycle();}
  }finally{if(source!=null)source.recycle();for(AccessibilityWindowInfo w:windows)w.recycle();}
  if(!expected.same(target(false)))return null;
  runs.sort((a,b)->Float.compare(a.box.top,b.box.top)==0?Float.compare(a.box.left,b.box.left):Float.compare(a.box.top,b.box.top));
  ArrayList<LiveTextIndex.Unit> flat=new ArrayList<>();for(TextRun r:runs)flat.addAll(r.units);
  return flat.isEmpty()?null:new LiveTextIndex(flat);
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
 /**
  * Read only accessible text in the explicit shape, after the same window
  * passed Android's screenshot security check. No password/sensitive fields.
  * A partially selected node without character bounds triggers OCR fallback.
  */
 private String liveText(Target expected,SmartSelectShape shape){
  if(Build.VERSION.SDK_INT<34||expected==null||!expected.same(target(false)))return null;
  Region selected=shape.region();ArrayList<Word> words=new ArrayList<>();
  List<AccessibilityWindowInfo> windows=getWindows();AccessibilityNodeInfo source=null;
  try{
   for(AccessibilityWindowInfo w:windows){if(w.getId()==expected.id){source=w.getRoot();break;}}
   if(source==null)return null;
   ArrayDeque<AccessibilityNodeInfo> stack=new ArrayDeque<>();stack.push(source);source=null;int visited=0;
   try{
    while(!stack.isEmpty()){
     AccessibilityNodeInfo n=stack.pop();
     try{
      if(++visited>3500)return null;
      if(!n.isVisibleToUser()||n.isPassword()||n.isAccessibilityDataSensitive())continue;
      Rect box=new Rect();n.getBoundsInScreen(box);if(box.isEmpty()||selected.quickReject(box))continue;
      CharSequence shown=n.getText();
      if(shown!=null&&shown.length()>0&&shown.length()<=5000){
       String value=shown.toString();Region excluded=new Region(box);excluded.op(selected,Region.Op.DIFFERENCE);
       if(excluded.isEmpty()){words.add(new Word(box,value));continue;}
       Bundle args=new Bundle();args.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX,0);
       args.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH,value.length());
       if(!n.refreshWithExtraData(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY,args))return null;
       Parcelable[] locations=n.getExtras().getParcelableArray(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY);
       if(locations==null||locations.length!=value.length())return null;
       StringBuilder chosen=new StringBuilder();boolean included=false;
       for(int ix=0;ix<value.length();ix++){
        Parcelable loc=locations[ix];if(loc instanceof RectF){RectF r=(RectF)loc;
         if(selected.contains((int)r.centerX(),(int)r.centerY())){chosen.append(value.charAt(ix));included=true;}
         else if(included&&Character.isWhitespace(value.charAt(ix)))chosen.append(' ');
        }
       }
       if(chosen.toString().trim().length()>0)words.add(new Word(box,chosen.toString()));
       continue;
      }
      for(int j=0;j<n.getChildCount();j++){AccessibilityNodeInfo ch=n.getChild(j);if(ch!=null)stack.push(ch);}
     }finally{n.recycle();}
    }
   }finally{while(!stack.isEmpty())stack.pop().recycle();}
  }finally{if(source!=null)source.recycle();for(AccessibilityWindowInfo w:windows)w.recycle();}
  if(!expected.same(target(false)))return null;
  words.sort((a,b)->a.box.top==b.box.top?Integer.compare(a.box.left,b.box.left):Integer.compare(a.box.top,b.box.top));
  StringBuilder out=new StringBuilder();for(Word w:words){if(out.length()>0)out.append('\n');out.append(w.text);if(out.length()>50000)return null;}
  return out.length()==0?null:out.toString();
 }
 private static final class Word {final Rect box;final String text;Word(Rect b,String t){box=new Rect(b);text=t;}}
 static boolean blank(Bitmap b){
  // Reject all-black / nearly black protected pixels (ordinary dark themes
  // still have bright text/artwork). Sampling bounded to 33×33 pixels.
  for(int y=0;y<33;y++)for(int x=0;x<33;x++){
   int c=b.getPixel(x*(b.getWidth()-1)/32,y*(b.getHeight()-1)/32);
   if(Color.red(c)>18||Color.green(c)>18||Color.blue(c)>18)return false;
  }return true;
 }
}
