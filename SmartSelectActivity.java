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
 private Bitmap screenshot;
 private boolean finalSelection; private LiveSelectOverlay projectionOverlay;
 private SmartSelectShape projectionShape;private int projectionWidth,projectionHeight;private boolean projectionText;
 private CropView view; private FrameLayout frame;
 private LinearLayout page; private TextView status;
 private EditText text;
 private WebView ocr; private volatile byte[] ocrImage;
 private byte[] pendingSave; private String pendingSaveKind;
 private SmartSelectService requestedService;
 // Ephemeral, one-use result handoff from our own authorized service. No
 // screen data in an Intent or persistent storage, unpredictable token.
 private static final class Pending {final String nonce;final Bitmap image;final String text;final boolean ocr;Pending(String n,Bitmap i,String t,boolean o){nonce=n;image=i;text=t;ocr=o;}}
 private static Pending pending;
 private static final String RESULT_TOKEN="smart_select_internal_result";
 static void showSelection(Context c,Bitmap image,String text,boolean ocr){
  if(pending!=null&&pending.image!=null)pending.image.recycle();
  String nonce=java.util.UUID.randomUUID().toString();pending=new Pending(nonce,image,text,ocr);
  new Handler(Looper.getMainLooper()).postDelayed(()->{if(pending!=null&&nonce.equals(pending.nonce)){if(pending.image!=null)pending.image.recycle();pending=null;}},12000);
  try{c.startActivity(new Intent(c,SmartSelectActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(RESULT_TOKEN,nonce));}
  catch(RuntimeException e){if(pending!=null&&nonce.equals(pending.nonce)){if(pending.image!=null)pending.image.recycle();pending=null;}}
 }
 private boolean takeResult(Intent i){
  Pending p=pending;
  if(i==null||p==null||!p.nonce.equals(i.getStringExtra(RESULT_TOKEN)))return false;
  pending=null;finalSelection=true;current=new WeakReference<>(this);session=++nextToken;interactive();
  if(p.text!=null){liveTextResult(p.text);return true;}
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
   a.screenshot=selected;a.finalSelection=true;a.finalReview(a.projectionText);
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
  current=new WeakReference<>(this);session=++nextToken;deadline=SystemClock.uptimeMillis()+2200;
  waitingProjection=false;waitingConsent=false;external=false;finalSelection=false;transparent();
  main.postDelayed(this::waitForService,80);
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
 private void waitForService(){
  if(destroyed||isFinishing())return;
  if(!active){if(SystemClock.uptimeMillis()<deadline)main.postDelayed(this::waitForService,100);else finish();return;}
  SmartSelectService service=SmartSelectService.connected;
  if(service!=null&&Build.VERSION.SDK_INT>=30){request(service);return;}
  if(SystemClock.uptimeMillis()<deadline&&Build.VERSION.SDK_INT>=30){main.postDelayed(this::waitForService,120);return;}
  prompt("Enable Smart Select once in Android Accessibility. Return to the desired app and launch this shortcut again. EdgeSwitch can restore authorization after a thaw if you have opted in. Or use the Android screen sharing option below.",true);
 }
 private void request(SmartSelectService service){
  // Hand off to accessibility overlay; finish our transparent launch task
  // so the real source resumes and remains live while drawing.
  service.beginLive();finish();
 }
 private void receive(Bitmap image,String problem){
  if(image==null){prompt(problem==null?"Capture unavailable.":problem,false);return;}
  screenshot=image;review();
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
 private void liveTextResult(String value){
  base();status.setText("Text selected from the live app. Edit or copy the highlighted selection.");
  EditText edit=new EditText(this);edit.setText(value);edit.setTextColor(fg());edit.setTextIsSelectable(true);edit.setSelectAllOnFocus(true);page.addView(edit,new LinearLayout.LayoutParams(-1,0,1));
  row("Copy text",()->{getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Smart Select",edit.getText().toString()));message("Selected live text copied.");},"Share text",()->{external=true;try{startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,edit.getText().toString()),"Share selected text"));}catch(Exception ex){external=false;message("No share app available.");}});
  row("Save text",()->saveBytes(edit.getText().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),"text/plain","txt","text"),"Close",this::finish);
 }
 private void review(){
  base();status.setText("Drag around text or an image. Move the selection or resize using the four corner handles.");
  view=new CropView(screenshot);page.addView(view,new LinearLayout.LayoutParams(-1,0,1));
  row("Read text",this::readText,"Copy image",()->imageAction("copy"));
  row("Save PNG",()->imageAction("save"),"Share image",()->imageAction("share"));
  row("Reset region",()->{cancelOcr();view.reset();status.setText("Draw a region, then choose an action.");},"Close",this::finish);
 }
 private void message(String m){if(!destroyed&&status!=null)status.setText(m);}
 private Bitmap selected(){
  if(finalSelection)return screenshot.copy(Bitmap.Config.ARGB_8888,false);
  int[] box=view.selection();
  Bitmap cropped=Bitmap.createBitmap(screenshot,box[0],box[1],box[2],box[3]);
  if(cropped==screenshot)cropped=screenshot.copy(Bitmap.Config.ARGB_8888,false);
  return cropped;
 }
 private void imageAction(String action){
  if(screenshot==null||(!finalSelection&&(view==null||view.destination.isEmpty()))||waitingProjection)return;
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
  if(screenshot==null||(!finalSelection&&(view==null||view.destination.isEmpty())))return;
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
  main.removeCallbacksAndMessages(null);cancelOcr();if(projectionOverlay!=null){projectionOverlay.close(false);projectionOverlay=null;}projectionShape=null;if(requestedService!=null){requestedService.cancel();requestedService=null;}
  if(waitingProjection){waitingProjection=false;stopService(new Intent(this,SmartSelectProjection.class));}
  if(view!=null){view.image=null;view=null;}if(screenshot!=null){screenshot.recycle();screenshot=null;}
  text=null;pendingSave=null;pendingSaveKind=null;
 }
 @Override public void onResume(){super.onResume();active=true;external=false;}
 @Override public void onPause(){active=false;cancelOcr();super.onPause();}
 @Override public void onStop(){
  super.onStop();if(!waitingConsent&&!external){clearCapture();finish();}
 }
 @Override public void onDestroy(){destroyed=true;clearCapture();if(current.get()==this)current.clear();super.onDestroy();}
 @Override public void onConfigurationChanged(Configuration c){
  super.onConfigurationChanged(c);if(waitingProjection||waitingConsent||requestedService!=null){clearCapture();prompt("Screen changed during capture. Open Smart Select again.",false);}
  else if(view!=null)view.invalidate();
 }
 private final class CropView extends View {
  Bitmap image;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  RectF destination=new RectF(), region=new RectF();float scale=1;int mode=-1;float oldX,oldY;boolean drawn=false;
  CropView(Bitmap b){super(SmartSelectActivity.this);image=b;setContentDescription("Screen region selector. Drag to draw, drag corners to resize, drag inside to move.");setFocusable(true);}
  void reset(){initial();invalidate();}
  void initial(){region.set(destination.left+destination.width()*.08f,destination.top+destination.height()*.08f,destination.right-destination.width()*.08f,destination.bottom-destination.height()*.08f);drawn=false;}
  @Override protected void onSizeChanged(int w,int h,int ow,int oh){
   if(image==null||w==0||h==0)return;
   int[] old=destination.isEmpty()?null:selection();scale=Math.min((float)w/image.getWidth(),(float)h/image.getHeight());float iw=image.getWidth()*scale,ih=image.getHeight()*scale;
   destination.set((w-iw)/2,(h-ih)/2,(w+iw)/2,(h+ih)/2);
   if(old==null)initial();else region.set(destination.left+old[0]*scale,destination.top+old[1]*scale,destination.left+(old[0]+old[2])*scale,destination.top+(old[1]+old[3])*scale);
  }
  @Override protected void onDraw(Canvas c){
   if(image==null||image.isRecycled())return;
   paint.setColor(Color.WHITE);c.drawBitmap(image,null,destination,paint);
   paint.setColor(0x99000000);
   c.drawRect(destination.left,destination.top,destination.right,region.top,paint);c.drawRect(destination.left,region.bottom,destination.right,destination.bottom,paint);
   c.drawRect(destination.left,region.top,region.left,region.bottom,paint);c.drawRect(region.right,region.top,destination.right,region.bottom,paint);
   paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setColor(0xff5af3df);c.drawRect(region,paint);paint.setStyle(Paint.Style.FILL);
   for(float x:new float[]{region.left,region.right})for(float y:new float[]{region.top,region.bottom}){paint.setColor(Color.WHITE);c.drawCircle(x,y,dp(7),paint);paint.setColor(0xff087b83);c.drawCircle(x,y,dp(4),paint);}
  }
  int[] selection(){return SmartSelectGeometry.box(region.left,region.top,region.right,region.bottom,destination.left,destination.top,scale,image.getWidth(),image.getHeight());}
  private float x(float n){return Math.max(destination.left,Math.min(destination.right,n));}
  private float y(float n){return Math.max(destination.top,Math.min(destination.bottom,n));}
  private boolean near(float x,float y,float a,float b){return Math.abs(x-a)<dp(18)&&Math.abs(y-b)<dp(18);}
  @Override public boolean onTouchEvent(android.view.MotionEvent e){
   float x=x(e.getX()),y=y(e.getY());
   switch(e.getActionMasked()){
    case MotionEvent.ACTION_DOWN:
     cancelOcr();getParent().requestDisallowInterceptTouchEvent(true);
     if(near(x,y,region.left,region.top))mode=1;else if(near(x,y,region.right,region.top))mode=2;else if(near(x,y,region.left,region.bottom))mode=3;else if(near(x,y,region.right,region.bottom))mode=4;
     else if(drawn&&region.contains(x,y))mode=5;else{mode=0;region.set(x,y,x,y);}
     oldX=x;oldY=y;return true;
    case MotionEvent.ACTION_MOVE:
     float min=Math.min(dp(16),Math.min(destination.width(),destination.height())/4);
     if(mode==0)region.set(Math.min(oldX,x),Math.min(oldY,y),Math.max(oldX,x),Math.max(oldY,y));
     if(mode==1||mode==3)region.left=Math.min(x,region.right-min);if(mode==2||mode==4)region.right=Math.max(x,region.left+min);
     if(mode==1||mode==2)region.top=Math.min(y,region.bottom-min);if(mode==3||mode==4)region.bottom=Math.max(y,region.top+min);
     if(mode==5){
      float dx=Math.max(destination.left-region.left,Math.min(destination.right-region.right,x-oldX));
      float dy=Math.max(destination.top-region.top,Math.min(destination.bottom-region.bottom,y-oldY));region.offset(dx,dy);oldX=x;oldY=y;
     }
     invalidate();return true;
    case MotionEvent.ACTION_UP:
     if(region.width()<dp(6)||region.height()<dp(6))initial();else drawn=true;
     mode=-1;invalidate();performClick();return true;
    case MotionEvent.ACTION_CANCEL: mode=-1;if(region.isEmpty())initial();invalidate();return true;
   }
   return true;
  }
  @Override public boolean performClick(){super.performClick();return true;}
 }
}
