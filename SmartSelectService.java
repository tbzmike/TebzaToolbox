package za.co.tebza.toolbox;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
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
 @Override public void onServiceConnected() {
  super.onServiceConnected();
  windowEvents(false);
  connected=this;
 }
 @Override public void onAccessibilityEvent(AccessibilityEvent e) {} // no event processing
 @Override public void onInterrupt() {cancel();}
 @Override public boolean onUnbind(android.content.Intent i){cancel();if(connected==this)connected=null;return super.onUnbind(i);}
 @Override public void onDestroy(){cancel();if(connected==this)connected=null;super.onDestroy();}
 private void windowEvents(boolean pending){
  // During an explicit request only, ask Android to refresh its interactive
  // window inventory on transitions. Events themselves are never inspected.
  try{AccessibilityServiceInfo info=getServiceInfo();if(info!=null){
   int desired=pending?AccessibilityEvent.TYPE_WINDOWS_CHANGED:0;
   if(info.eventTypes!=desired){info.eventTypes=desired;setServiceInfo(info);}
  }}catch(RuntimeException ignored){}
 }
 void cancel(){serial++;busy=false;main.removeCallbacksAndMessages(null);windowEvents(false);}
 private static final class Target {
  int id,layer; String pkg; Rect bounds; ArrayList<Rect> sensitive=new ArrayList<>();
  Target(int i,int l,String p,Rect b){id=i;layer=l;pkg=p;bounds=b;}
  boolean same(Target other){return other!=null&&id==other.id&&pkg.equals(other.pkg)&&bounds.equals(other.bounds);}
 }
 private Target target() {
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
 void request(Result out){
  if(Build.VERSION.SDK_INT<30){out.done(null,"Accessibility capture needs Android 11 or newer.");return;}
  if(getSystemService(KeyguardManager.class).isKeyguardLocked()){out.done(null,"Unlock your phone first.");return;}
  if(busy){out.done(null,"A selection is already in progress.");return;}
  long token=++serial;busy=true;windowEvents(true);
  // After thaw, a connected AccessibilityService can briefly have no
  // accessible application window. Wait only within this user-initiated
  // request; never collect screen events or retry the screenshot itself.
  long discoverUntil=SystemClock.uptimeMillis()+3000;
  main.postDelayed(()->discover(token,discoverUntil,null,out),220);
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
