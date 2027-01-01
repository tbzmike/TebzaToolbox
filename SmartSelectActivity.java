package za.co.tebza.toolbox;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.lang.ref.WeakReference;

/** Translucent entry over the source app. Capture is one-shot, crop is local. */
public final class SmartSelectActivity extends Activity {
 static final String ROUTE="tebzatools://open/select_text_on_screen";
 private static final int PROJECTION=811, DOCUMENT=812;
 private static long nextToken;
 private static WeakReference<SmartSelectActivity> current=new WeakReference<>(null);
 private final Handler main=new Handler(Looper.getMainLooper());
 private long session; private volatile int job;
 private volatile boolean active,destroyed; private boolean external,waitingProjection,waitingConsent;
 private long deadline;
 private boolean waitingService,waitingMessage,knownServiceWait;
 private static final long FIRST_WAIT=2200,KNOWN_WAIT=22000;
 private static final String PRIOR_BOUND="prior_real_accessibility_connection";
 private Bitmap screenshot;
 private LiveSelectOverlay projectionOverlay;
 private SmartSelectShape projectionShape;private int projectionWidth,projectionHeight;private boolean projectionText;
 private FrameLayout frame;
 private LinearLayout page; private TextView status;
 private EditText text;
 private WebView ocr; private volatile byte[] ocrImage;
 private byte[] pendingSave; private String pendingSaveKind;
 // Ephemeral, one-use result handoff from our own authorized service. No
 // screen data in an Intent or persistent storage, unpredictable token.
 private static final class Pending {final String nonce;final Bitmap image;final boolean ocr;Pending(String n,Bitmap i,boolean o){nonce=n;image=i;ocr=o;}}
 private static Pending pending;
 private static final String RESULT_TOKEN="smart_select_internal_result";
 static void showSelection(Context c,Bitmap image,boolean ocr){
  if(pending!=null&&pending.image!=null)pending.image.recycle();
  String nonce=java.util.UUID.randomUUID().toString();pending=new Pending(nonce,image,ocr);
  new Handler(Looper.getMainLooper()).postDelayed(()->{if(pending!=null&&nonce.equals(pending.nonce)){if(pending.image!=null)pending.image.recycle();pending=null;}},12000);
  try{c.startActivity(new Intent(c,SmartSelectActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(RESULT_TOKEN,nonce));}
  catch(RuntimeException e){if(pending!=null&&nonce.equals(pending.nonce)){if(pending.image!=null)pending.image.recycle();pending=null;}}
 }
 private boolean takeResult(Intent i){
  Pending p=pending;
  if(i==null||p==null||!p.nonce.equals(i.getStringExtra(RESULT_TOKEN)))return false;
  pending=null;current=new WeakReference<>(this);session=++nextToken;interactive();
  screenshot=p.image;finalReview(p.ocr);return true;
 }

 static boolean isRoute(Intent i){return i!=null&&(ROUTE.equals(i.getDataString())||(i.getComponent()!=null&&i.getComponent().getClassName().endsWith(".tool.select_text_on_screen")));}
 static boolean isPending(long token){SmartSelectActivity a=current.get();return a!=null&&!a.destroyed&&a.active&&a.waitingProjection&&a.session==token;}
 static void projectionResult(long token,Bitmap bitmap,String error){
  SmartSelectActivity a=current.get();
  if(a==null||!isPending(token)){if(bitmap!=null)bitmap.recycle();return;}
  a.waitingProjection=false;
  if(bitmap==null||a.projectionShape==null){if(bitmap!=null)bitmap.recycle();a.prompt(error==null?"Capture unavailable.":error,false);return;}
  try{
   Path path=new Path(a.projectionShape.path);Matrix scale=new Matrix();scale.setScale((float)bitmap.getWidth()/a.projectionWidth,(float)bitmap.getHeight()/a.projectionHeight);path.transform(scale);
   Bitmap selected=new SmartSelectShape(path).crop(bitmap,new Rect(0,0,bitmap.getWidth(),bitmap.getHeight()));
   if(SmartSelectService.blank(selected)){selected.recycle();a.prompt("Blank or protected screen. No capture available.",false);return;}
   a.screenshot=selected;a.finalReview(a.projectionText);
  }catch(Exception e){a.prompt("The screen geometry changed. Select again.",false);}
  finally{bitmap.recycle();a.projectionShape=null;}

 }
 @Override public void onCreate(Bundle state){
  super.onCreate(state);SmartSelectProvider.cleanup(this);
  // A new direct launch is the explicit one-shot action. No event-driven capture.
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
  getWindow().setBackgroundDrawableResource(android.R.color.transparent);
  frame=new FrameLayout(this);frame.setBackgroundColor(Color.TRANSPARENT);setContentView(frame);
  if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);
  if(!takeResult(getIntent()))startSession();
 }
 @Override protected void onNewIntent(Intent i){
  super.onNewIntent(i);setIntent(i);clearCapture();if(!takeResult(i))startSession();
 }
 private void startSession(){
  current=new WeakReference<>(this);session=++nextToken;
  waitingProjection=false;waitingConsent=false;external=false;transparent();
  final long expected=session;waitingService=true;waitingMessage=false;
  // Only a prior actual native connection or the current exact Android
  // authorization warrants the longer, user-visible thaw grace period.
  boolean previouslyAuthorized=Build.VERSION.SDK_INT>=30&&(Boolean.TRUE.equals(nativeAuthorization())
          ||getSharedPreferences("smart_select_settings",MODE_PRIVATE).getBoolean(PRIOR_BOUND,false));
  knownServiceWait=previouslyAuthorized;deadline=SystemClock.uptimeMillis()+(previouslyAuthorized?KNOWN_WAIT:FIRST_WAIT);
  main.postDelayed(()->{if(session==expected&&waitingService)waitForService();},80);
  main.postDelayed(()->{if(session==expected&&waitingService){waitForService();if(waitingService&&active&&previouslyAuthorized)showWaitingService();}},FIRST_WAIT);
  main.postDelayed(()->{if(session==expected&&waitingService)waitForService();},previouslyAuthorized?KNOWN_WAIT:FIRST_WAIT);
 }
 private static final String RESULT_SCREENSHOT="allow_result_screenshots";
 private boolean allowResultScreenshots(){return getSharedPreferences("smart_select_settings",MODE_PRIVATE).getBoolean(RESULT_SCREENSHOT,false);}
 private void protectOwnResult(Window window){
  if(window==null)return;
  if(allowResultScreenshots())window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
  else window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
 }
 private void transparent(){
  // This flag belongs only to our result UI. Never alter any source app.
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
  frame.removeAllViews();frame.setBackgroundColor(Color.TRANSPARENT);
  // During the short capture transition, do not obstruct the application's
  // accessible window or intercept a visible password field.
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
 }
 private void interactive(){
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
 }
 private Boolean nativeAuthorization(){
  try{
   if(Settings.Secure.getInt(getContentResolver(),Settings.Secure.ACCESSIBILITY_ENABLED,0)!=1)return false;
   String raw=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
   if(raw==null)return null;
   ComponentName own=new ComponentName(this,SmartSelectService.class);
   for(String entry:raw.split(":"))if(own.equals(ComponentName.unflattenFromString(entry)))return true;
  }catch(RuntimeException ignored){return null;}
  return false;
 }
 static void recordNativeConnection(SmartSelectService service){
  android.content.SharedPreferences p=service.getSharedPreferences("smart_select_settings",MODE_PRIVATE);
  if(!p.getBoolean(PRIOR_BOUND,false))p.edit().putBoolean(PRIOR_BOUND,true).apply();
  SmartSelectActivity a=current.get();
  // Same-process callback from the genuine native AccessibilityService, not
  // a broadcast or an externally supplied claim. Only one explicit launch.
  if(a!=null)a.main.post(()->{if(a.waitingService&&SmartSelectService.connected==service)a.waitForService();});
 }
 private void waitForService(){
  if(!waitingService||destroyed||isFinishing())return;
  if(!active)return; // onResume checks again; onStop and user Cancel dispose this launch.
  SmartSelectService service=SmartSelectService.connected;
  Boolean nativeState=nativeAuthorization();
  // A genuine still-connected service is proof of the native connection even
  // if an OEM hides the Settings list; a known revoked entry always wins.
  if(service!=null&&Build.VERSION.SDK_INT>=30&&!Boolean.FALSE.equals(nativeState)){request(service);return;}
  long now=SystemClock.uptimeMillis();
  if(now<deadline&&Build.VERSION.SDK_INT>=30){if(now>=deadline-(KNOWN_WAIT-FIRST_WAIT)&&deadline-now>0&&knownServiceWait)showWaitingService();return;}
  waitingService=false;
  prompt(Boolean.TRUE.equals(nativeState)?"Android has authorized Smart Select but did not reconnect the service yet. Try opening the shortcut again, or check Android Accessibility. Screen sharing remains optional.":
   "Enable Smart Select once in Android Accessibility. Return to the desired app and launch this shortcut again. EdgeSwitch can restore authorization after a verified thaw if you have opted in. Or use the Android screen sharing option below.",true);
 }
 private void showWaitingService(){
  if(waitingMessage||!waitingService||destroyed||!active)return;waitingMessage=true;
  // The original source remains visible under this brief translucent banner.
  // No permission or capture operation is attempted by the waiting entry.
  interactive();frame.removeAllViews();frame.setBackgroundColor(Color.TRANSPARENT);
  LinearLayout strip=new LinearLayout(this);strip.setOrientation(LinearLayout.VERTICAL);strip.setPadding(dp(12),dp(8),dp(12),dp(8));
  android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();shape.setColor(0xee172531);shape.setCornerRadius(dp(18));strip.setBackground(shape);
  TextView hint=new TextView(this);hint.setText("Waiting for Android to reconnect Smart Select…");hint.setTextSize(15);hint.setTextColor(Color.WHITE);hint.setGravity(Gravity.CENTER);
  strip.addView(hint,new LinearLayout.LayoutParams(-1,-2));
  ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);strip.addView(progress,new LinearLayout.LayoutParams(-1,dp(8)));
  Button cancel=button("Cancel",()->{waitingService=false;finish();});strip.addView(cancel,new LinearLayout.LayoutParams(-1,-2));
  FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);params.topMargin=dp(45);params.leftMargin=params.rightMargin=dp(12);frame.addView(strip,params);
 }
 private void request(SmartSelectService service){
  waitingService=false;main.removeCallbacksAndMessages(null);
  // Genuine service connection is the only trigger. Finish the translucent
  // entry so the original source resumes below the live selection overlay.
  service.beginLive();finish();
 }
 private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private boolean dark(){return (getResources().getConfiguration().uiMode&48)==32;}
 private int bg(){return dark()?0xff101923:0xfff4f7fb;}
 private int fg(){return dark()?0xffe9f1f7:0xff122334;}
 private int accent(){return dark()?0xff75e6e0:0xff087b83;}
 private void base(){
  interactive();protectOwnResult(getWindow());frame.removeAllViews();frame.setBackgroundColor(bg());
  page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);page.setPadding(dp(14),dp(10),dp(14),dp(10));
  frame.addView(page,new FrameLayout.LayoutParams(-1,-1));
  page.setOnApplyWindowInsetsListener((v,i)->{
   v.setPadding(dp(14)+i.getSystemWindowInsetLeft(),dp(8)+i.getSystemWindowInsetTop(),dp(14)+i.getSystemWindowInsetRight(),dp(8)+i.getSystemWindowInsetBottom());return i;
  });
  page.requestApplyInsets();
  TextView title=new TextView(this);title.setText("Smart Select / Select Text");title.setTextSize(24);title.setTypeface(null,1);title.setTextColor(accent());page.addView(title);
  Switch ownProtection=new Switch(this);ownProtection.setText("Allow screenshots of results");ownProtection.setTextSize(12);ownProtection.setTextColor(fg());
  ownProtection.setChecked(allowResultScreenshots());ownProtection.setContentDescription("Allow screenshots of Smart Select results only. Other apps' screen protection cannot be overridden.");
  ownProtection.setOnCheckedChangeListener((b,allow)->{
   getSharedPreferences("smart_select_settings",MODE_PRIVATE).edit().putBoolean(RESULT_SCREENSHOT,allow).apply();protectOwnResult(getWindow());
   message(allow?"Result screenshots allowed. Protected source apps remain protected.":"Smart Select results protected from screenshots.");
  });
  page.addView(ownProtection,new LinearLayout.LayoutParams(-1,-2));
  status=new TextView(this);status.setTextSize(14);status.setTextColor(fg());status.setPadding(0,dp(6),0,dp(8));page.addView(status);
 }
 private Button button(String label,Runnable task){
  Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(42));b.setOnClickListener(v->task.run());return b;
 }
 private void row(String a,Runnable x,String b,Runnable y){
  LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);
  l.addView(button(a,x),new LinearLayout.LayoutParams(0,-2,1));
  l.addView(button(b,y),new LinearLayout.LayoutParams(0,-2,1));page.addView(l);
 }
 private void prompt(String message,boolean setup){
  base();status.setText(message);
  if(setup||Build.VERSION.SDK_INT>=30)page.addView(button("Accessibility settings",()->{
   // No fake grant; explicit Android settings prompt only.
   try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));finish();}catch(Exception e){status.setText("Open Android Settings > Accessibility > Toolbox Smart Select.");}
  }));
  page.addView(button("Capture with Android screen sharing",()->{
   new AlertDialog.Builder(this).setTitle("Capture one visible screen?")
    .setMessage("Android will ask for permission to capture the current display. Smart Select stops screen sharing after one screenshot. Protected apps stay blank. Avoid selecting private or password content.")
    .setPositiveButton("Continue",(d,w)->prepareProjectionSelection()).setNegativeButton("Cancel",null).show();
  }));
  page.addView(button("Close",this::finish));
 }
 private void prepareProjectionSelection(){
  // System sharing is fallback only; draw the live region before asking
  // Android for the one-shot screen capture consent.
  transparent();interactive();protectOwnResult(getWindow());projectionOverlay=new LiveSelectOverlay(this,new LiveSelectOverlay.Action(){
   public void dismissed(){projectionOverlay=null;finish();}
   public void selected(SmartSelectShape shape,boolean text){
    projectionOverlay=null;projectionShape=shape;projectionText=text;
    android.util.DisplayMetrics m=new android.util.DisplayMetrics();getWindowManager().getDefaultDisplay().getRealMetrics(m);projectionWidth=m.widthPixels;projectionHeight=m.heightPixels;projectionConsent();
   }
  });projectionOverlay.showInActivity(frame);
 }
 private void projectionConsent(){
  if(getSystemService(KeyguardManager.class).isKeyguardLocked()){status.setText("Unlock your phone first.");return;}
  waitingConsent=true;transparent();
  try{
   MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
   Intent consent=Build.VERSION.SDK_INT>=34?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):manager.createScreenCaptureIntent();
   startActivityForResult(consent,PROJECTION);
  }catch(Exception e){waitingConsent=false;prompt("Android screen sharing is unavailable.",false);}
 }
 @Override protected void onActivityResult(int code,int r,Intent data){
  super.onActivityResult(code,r,data);
  if(code==PROJECTION){
   waitingConsent=false;
   if(r!=RESULT_OK||data==null){prompt("Screen sharing permission denied. Nothing was captured.",false);return;}
   waitingProjection=true;
   final long expected=session;
   main.post(()->{if(destroyed||session!=expected||!waitingProjection)return;
    try{startForegroundService(new Intent(this,SmartSelectProjection.class).putExtra("token",session).putExtra("grant",data));}
    catch(Exception e){waitingProjection=false;prompt("Android did not allow the screen capture service.",false);}
   });
  }else if(code==DOCUMENT){
   external=false;byte[] image=pendingSave;pendingSave=null;String kind=pendingSaveKind;pendingSaveKind=null;
   if(r==RESULT_OK&&data!=null&&data.getData()!=null&&image!=null){
    Uri uri=data.getData();new Thread(()->{
     try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException();out.write(image);main.post(()->message("Saved selected "+kind+"."));}
     catch(Exception e){main.post(()->message("Could not save the selection."));}
    },"SmartSelect-save").start();
   }
  }
 }
 private void finalReview(boolean ocrFallback){
  base();status.setText(ocrFallback?"Text is not exposed by the source app. Use offline OCR for the selected region.":"Selected region · transparent pixels outside your shape");
  ImageView image=new ImageView(this);image.setImageBitmap(screenshot);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setContentDescription("Captured selected region only");page.addView(image,new LinearLayout.LayoutParams(-1,0,1));
  row("Copy image",()->imageAction("copy"),"Share image",()->imageAction("share"));
  row("Save PNG",()->imageAction("save"),"Offline OCR",this::readText);
  page.addView(button("Close",this::finish));
 }
 private void message(String m){if(!destroyed&&status!=null)status.setText(m);}
 private Bitmap selected(){return screenshot.copy(Bitmap.Config.ARGB_8888,false);}
 private void imageAction(String action){
  if(screenshot==null||waitingProjection)return;
  cancelOcr();int request=++job;Bitmap crop=selected();message("Preparing selected image…");
  new Thread(()->{
   try{
    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    if(!crop.compress(Bitmap.CompressFormat.PNG,100,bytes))throw new IOException();
    byte[] png=bytes.toByteArray();
    if(!active||destroyed||request!=job)return;
    Uri staged=("copy".equals(action)||"share".equals(action))?SmartSelectProvider.create(this,png):null;
    main.post(()->{if(!active||destroyed||request!=job){if(staged!=null)SmartSelectProvider.discard(this,staged);return;}
     switch(action){
      case "copy":case "share":
       // Carry only the selected region, not the full screen.
       try{Uri u=staged;
        if(action.equals("copy")){getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newUri(getContentResolver(),"Smart Select image",u));message("Image copied. Paste in an app that accepts images (expires after five minutes).");}
        else{Intent share=new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);share.setClipData(ClipData.newUri(getContentResolver(),"Smart Select image",u));
         external=true;startActivity(Intent.createChooser(share,"Share selection"));message("Share the selected image.");}
       }catch(Exception e){external=false;message("Unable to "+action+" the image.");}
       break;
      case "save":saveBytes(png,"image/png","png","image");
     }
    });
   }catch(Exception e){main.post(()->message("Could not prepare image."));}
   finally{crop.recycle();}
  },"SmartSelect-encode").start();
 }
 private void saveBytes(byte[] bytes,String mime,String extension,String kind){
  String name="SmartSelect-"+System.currentTimeMillis()+"."+extension;
  // Explicit save to Android's own document picker, no storage permission.
  pendingSave=bytes;pendingSaveKind=kind;external=true;
  try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,name),DOCUMENT);}
  catch(Exception e){external=false;pendingSave=null;pendingSaveKind=null;message("No file picker is available.");}
 }
 private void readText(){
  if(screenshot==null)return;
  cancelOcr();int request=++job;Bitmap crop=selected();message("Preparing offline English OCR…");
  new Thread(()->{
   try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    crop.compress(Bitmap.CompressFormat.PNG,100,bytes);byte[] png=bytes.toByteArray();
    main.post(()->{if(active&&!destroyed&&request==job)startOcr(png,request);});
   }catch(Exception e){main.post(()->message("Could not read this selection."));}
   finally{crop.recycle();}
  },"SmartSelect-OCR-prepare").start();
 }
 private void startOcr(byte[] bytes,int request){
  ocrImage=bytes;ocr=new WebView(this);
  ocr.setBackgroundColor(Color.TRANSPARENT);ocr.getSettings().setJavaScriptEnabled(true);
  ocr.getSettings().setAllowFileAccess(false);ocr.getSettings().setAllowContentAccess(false);ocr.getSettings().setBlockNetworkLoads(false);ocr.getSettings().setDomStorageEnabled(false);
  // Only bundled OCR assets and the in-memory cropped image may be accessed.
  ocr.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
   @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
    String path=r.getUrl().getPath();
    if(!"https".equals(r.getUrl().getScheme())||!"smart-select.invalid".equals(r.getUrl().getHost()))return empty();
    if("/selection.png".equals(path)){byte[] b=ocrImage;return b==null?empty():new WebResourceResponse("image/png",null,new ByteArrayInputStream(b));}
    if("/smart-select-ocr.html".equals(path)||path!=null&&path.matches("/vendor/(tesseract\\.min\\.js|worker\\.min\\.js|tesseract-core-lstm\\.wasm\\.js|eng\\.traineddata\\.gz)")){
     try{return new WebResourceResponse(path.endsWith(".html")?"text/html":path.endsWith(".js")?"application/javascript":"application/octet-stream","UTF-8",getAssets().open(path.substring(1)));}
     catch(Exception e){return empty();}
    }
    return empty();
   }
  });
  ocr.addJavascriptInterface(new OcrBridge(request),"Result");
  // Visible tiny WebView prevents background worker throttling; no browser chrome.
  frame.addView(ocr,new FrameLayout.LayoutParams(1,1,Gravity.TOP|Gravity.LEFT));
  ocr.loadUrl("https://smart-select.invalid/smart-select-ocr.html");
  main.postDelayed(()->{if(request==job&&ocr!=null){cancelOcr();message("Text recognition timed out. Try a smaller region.");}},45000);
 }
 private static WebResourceResponse empty(){return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));}
 private final class OcrBridge {
  final int request;OcrBridge(int r){request=r;}
  @JavascriptInterface public void progress(int n){main.post(()->{if(request==job&&ocr!=null)message("Reading English text offline… "+Math.max(0,Math.min(100,n))+"%");});}
  @JavascriptInterface public void done(String value){main.post(()->{
   if(request!=job||ocr==null||!active)return;cancelOcr();
   if(value==null||value.trim().isEmpty()){message("No text detected. Draw a clearer region and try again.");return;}
   final EditText field=new EditText(SmartSelectActivity.this);text=field;field.setText(value.substring(0,Math.min(50000,value.length())));field.setMinLines(3);field.setMaxLines(10);field.setSelectAllOnFocus(false);
   LinearLayout content=new LinearLayout(SmartSelectActivity.this);content.setPadding(dp(16),dp(4),dp(16),dp(8));content.setOrientation(LinearLayout.VERTICAL);content.addView(field,new LinearLayout.LayoutParams(-1,-2));
   AlertDialog dialog=new AlertDialog.Builder(SmartSelectActivity.this).setTitle("Recognized text (English)").setView(content).setNegativeButton("Close",null).create();
   LinearLayout actions=new LinearLayout(SmartSelectActivity.this);actions.setOrientation(LinearLayout.HORIZONTAL);
   actions.addView(button("Copy",()->{getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Smart Select",field.getText().toString()));dialog.dismiss();message("Selected text copied.");}),new LinearLayout.LayoutParams(0,-2,1));
   actions.addView(button("Share",()->{String result=field.getText().toString();dialog.dismiss();external=true;try{startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,result),"Share text"));}catch(Exception e){external=false;message("No share app available.");}}),new LinearLayout.LayoutParams(0,-2,1));
   actions.addView(button("Save text",()->{byte[] result=field.getText().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);dialog.dismiss();saveBytes(result,"text/plain","txt","text");}),new LinearLayout.LayoutParams(0,-2,1));
   content.addView(actions);dialog.setOnDismissListener(d->{text=null;});protectOwnResult(dialog.getWindow());dialog.show();
   message("Review or edit OCR text before copying it.");
  });}
  @JavascriptInterface public void failed(){main.post(()->{if(request==job&&ocr!=null){cancelOcr();message("Offline text recognition failed. Try a clearer selection.");}});}
 }
 private void cancelOcr(){
  job++;ocrImage=null;if(ocr!=null){ocr.stopLoading();ocr.removeJavascriptInterface("Result");frame.removeView(ocr);ocr.destroy();ocr=null;}
 }
 private void clearCapture(){
  waitingService=false;main.removeCallbacksAndMessages(null);cancelOcr();if(projectionOverlay!=null){projectionOverlay.close(false);projectionOverlay=null;}projectionShape=null;
  if(waitingProjection){waitingProjection=false;stopService(new Intent(this,SmartSelectProjection.class));}
  if(screenshot!=null){screenshot.recycle();screenshot=null;}
  text=null;pendingSave=null;pendingSaveKind=null;
 }
 @Override public void onResume(){super.onResume();active=true;external=false;if(waitingService)waitForService();}
 @Override public void onPause(){active=false;cancelOcr();super.onPause();}
 @Override public void onStop(){
  super.onStop();if(!waitingConsent&&!external){clearCapture();finish();}
 }
 @Override public void onDestroy(){destroyed=true;clearCapture();if(current.get()==this)current.clear();super.onDestroy();}
 @Override public void onConfigurationChanged(Configuration c){
  super.onConfigurationChanged(c);if(waitingProjection||waitingConsent||projectionOverlay!=null){clearCapture();prompt("Screen changed during capture. Open Smart Select again.",false);}
 }
}
