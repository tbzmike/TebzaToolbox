package za.co.tebza.toolbox;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.hardware.*;
import android.hardware.camera2.*;
import android.os.*;

import android.webkit.*;
import android.widget.Toast;
import org.json.JSONObject;

public class Main extends Activity implements SensorEventListener {
 WebView w; TransferController transfer; PdfPreview pdfPreview; SensorManager sm; CameraManager cm; String lamp; int mode; volatile boolean active;boolean visible,routeReady,sensorAsk,gpsWanted,gpsAsk,gpsRegistered,torchAfterGrant;
 volatile String toolId="";volatile long toolGeneration;int permissionCode;long permissionGeneration,pendingGeneration;String btAfterGrant;long btGeneration;
 void js(String s){if(w!=null)w.evaluateJavascript(s,null);}
 void note(String s){js("notice("+JSONObject.quote(s)+")");}
 public void onCreate(Bundle b){
  super.onCreate(b);
  // Compatibility for EdgeSwitch records created before the dedicated shortcut
  // was indexed; do not load the Toolbox WebView over the requested source.
  if(SmartSelectActivity.isRoute(getIntent())){startActivity(new Intent(this,SmartSelectActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));finish();return;}
  if(WhatsAppCleanerActivity.isRoute(getIntent())){startActivity(new Intent(this,WhatsAppCleanerActivity.class));finish();return;}
  transfer=new TransferController(this);pdfPreview=new PdfPreview(this);PdfPreview.purge(this);
  UpdateWatch.channel(this);UpdateWatch.ensureScheduled(this);UpdateDownload.clean(this);UpdateDownload.recover(this);
  sm=getSystemService(SensorManager.class);cm=getSystemService(CameraManager.class);
  configure();w=new WebView(this);chrome();android.widget.FrameLayout root=new android.widget.FrameLayout(this);root.addView(w);setContentView(root);
  root.setOnApplyWindowInsetsListener((v,in)->{v.setPadding(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());return in.consumeSystemWindowInsets();});
  w.getSettings().setMediaPlaybackRequiresUserGesture(false);w.getSettings().setJavaScriptEnabled(true);w.getSettings().setDomStorageEnabled(true);
  w.getSettings().setAllowContentAccess(false);w.getSettings().setAllowFileAccess(false);
  if(Build.VERSION.SDK_INT>=29&&Build.VERSION.SDK_INT<33)w.getSettings().setForceDark(0);
  w.setWebViewClient(new WebViewClient(){
   public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
    String u=r.getUrl().toString();
    if(u.equals("file:///android_asset/migrate.html"))return null;
    if(u.startsWith("https://toolbox.invalid/"))try{
     String file=r.getUrl().getPath().substring(1);
     if(file.matches("(vendor/)?[A-Za-z0-9.-]+"))return new WebResourceResponse(file.endsWith(".js")?"application/javascript":file.endsWith(".css")?"text/css":file.endsWith(".html")?"text/html":"application/octet-stream","UTF-8",getAssets().open(file));
    }catch(Exception e){}
    return new WebResourceResponse("text/plain","UTF-8",new java.io.ByteArrayInputStream(new byte[0]));
   }
   public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
   public void onPageFinished(WebView v,String url){if(url.startsWith("file:"))v.evaluateJavascript("JSON.stringify([localStorage.fav,localStorage.recent,localStorage.mm])",r->{getSharedPreferences("state",0).edit().putString("old",r).apply();v.loadUrl("https://toolbox.invalid/index.html");});else route();}
  });
  w.addJavascriptInterface(new Bridge(),"Native");w.loadUrl(getSharedPreferences("state",0).contains("old")?"https://toolbox.invalid/index.html":"file:///android_asset/migrate.html");
 }
 void route(){
  Intent i=getIntent();String c=i.getComponent()==null?"":i.getComponent().getClassName(),id="";
  if(TransferController.shareAction(i)){id="file_transfer";transfer.incoming(i);}
  else if(c.startsWith(getPackageName()+".tool."))id=c.substring(c.lastIndexOf('.')+1);
  else if(i.getData()!=null && "tebzatools".equals(i.getScheme()) && "open".equals(i.getData().getHost()))id=i.getData().getLastPathSegment();
  routeReady=true;js("openTool("+JSONObject.quote(id)+")");
  if(id.isEmpty())maybePromptUpdates();
 }
 void maybePromptUpdates(){
  if(routeReady&&active&&toolId.isEmpty()&&permissionCode==0&&Build.VERSION.SDK_INT>=33&&UpdateWatch.enabled(this)&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0&&!UpdateWatch.prefs(this).getBoolean("permission_requested",false)){
   UpdateWatch.prefs(this).edit().putBoolean("permission_requested",true).apply();requestForTool(41,new String[]{"android.permission.POST_NOTIFICATIONS"});
  }
 }
 boolean requestForTool(int code,String[] permissions){if(!active||permissionCode!=0)return false;permissionCode=code;permissionGeneration=toolGeneration;requestPermissions(permissions,code);return true;}
 public void onBackPressed(){w.evaluateJavascript("!!window.current||!!window.moreAppsOpen",r->{if("true".equals(r))js("window.moreAppsOpen?home():window.colourBack?colourBack():home()");else finish();});}
 
 android.location.LocationManager gps;
 android.location.LocationListener listener=new android.location.LocationListener(){
  public void onLocationChanged(android.location.Location l){if(active&&gpsWanted&&gpsRegistered)js("positionUpdate("+l.getLatitude()+","+l.getLongitude()+","+l.getAccuracy()+","+(l.hasSpeed()?l.getSpeed()*3.6:"null")+","+(l.hasAltitude()?l.getAltitude():"null")+")");}
  public void onProviderDisabled(String n){js("if(typeof lastGPS!=='undefined'){lastGPS=null;if(document.getElementById('gpsStart'))document.getElementById('gpsStart').hidden=false}");note("Turn on location services");}
  public void onProviderEnabled(String n){}
  public void onStatusChanged(String n,int s,Bundle b){}
 };
 PermissionRequest pending;ValueCallback<android.net.Uri[]> picker;
 byte[] output;android.speech.tts.TextToSpeech speech;
 boolean darkMode(){return (getResources().getConfiguration().uiMode&48)==32;}
 public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);js("themeChange("+darkMode()+")");}
 void configure(){
  gps=getSystemService(android.location.LocationManager.class);
  if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
 }
 void chrome(){
  w.setWebChromeClient(new WebChromeClient(){
   public void onPermissionRequest(PermissionRequest r){
    if(!active||!"toolbox.invalid".equals(r.getOrigin().getHost())||pending!=null||permissionCode!=0||toolId.isEmpty()){r.deny();return;}
    java.util.ArrayList<String> list=new java.util.ArrayList<>();
    for(String s:r.getResources()){
     String p=s.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE)?"android.permission.CAMERA":s.equals(PermissionRequest.RESOURCE_AUDIO_CAPTURE)?"android.permission.RECORD_AUDIO":null;
     if(p==null||!(s.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE)?videoAllowed(toolId):audioAllowed(toolId))){r.deny();return;}if(checkSelfPermission(p)!=0)list.add(p);
    }
    if(list.size()==0)r.grant(r.getResources());else{pending=r;pendingGeneration=toolGeneration;if(!requestForTool(21,list.toArray(new String[0]))){pending=null;r.deny();}}
   }
   public void onPermissionRequestCanceled(PermissionRequest p){if(p==pending)pending=null;}
   public boolean onShowFileChooser(WebView view,ValueCallback<android.net.Uri[]> cb,FileChooserParams f){
    if(picker!=null)picker.onReceiveValue(null);picker=cb;
    // Respect the active utility's file type while retaining a general picker
    // for untyped imports. Never invoke a third-party handler for a file path.
    java.util.ArrayList<String> mimeTypes=new java.util.ArrayList<>();
    for(String raw:f.getAcceptTypes()==null?new String[0]:f.getAcceptTypes())if(raw!=null)for(String m:raw.split(",")){
     m=m.trim();if(m.matches("[A-Za-z0-9.+-]+/([A-Za-z0-9.+-]+|\\*)")&&!mimeTypes.contains(m))mimeTypes.add(m);
    }
    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mimeTypes.size()==1?mimeTypes.get(0):"*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,f.getMode()==1);
    if(mimeTypes.size()>1)i.putExtra(Intent.EXTRA_MIME_TYPES,mimeTypes.toArray(new String[0]));
    try{startActivityForResult(i,24);}catch(Exception e){picker=null;cb.onReceiveValue(null);}return true;
   }
  });
 }
 public void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(transfer.result(code,result,data))return;
  if(code==40&&result==RESULT_OK&&data!=null)startForegroundService(new Intent(this,Capture.class).putExtra("result",data));
  if(code==24&&picker!=null){
   java.util.ArrayList<android.net.Uri> files=new java.util.ArrayList<>();
   if(result==RESULT_OK&&data!=null){
    if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++)files.add(data.getClipData().getItemAt(i).getUri());}
    else if(data.getData()!=null)files.add(data.getData());
   }
   files.removeIf(u->u==null||!"content".equals(u.getScheme()));
   picker.onReceiveValue(files.isEmpty()?null:files.toArray(new android.net.Uri[0]));picker=null;
  }
  if(code==25){
   byte[] bytes=output;output=null;
   if(result==RESULT_OK&&data!=null&&data.getData()!=null&&bytes!=null){
    android.net.Uri uri=data.getData();
    new Thread(()->{try(java.io.OutputStream o=getContentResolver().openOutputStream(uri)){o.write(bytes);runOnUiThread(()->Toast.makeText(this,"Saved",0).show());}catch(Exception e){runOnUiThread(()->note("Unable to save"));}}).start();
   }
  }
  if(code==26&&result==RESULT_OK&&data!=null){java.util.List<String> r=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);if(r!=null&&!r.isEmpty())note(r.get(0));}
 }
 static boolean videoAllowed(String id){return java.util.Arrays.asList("magnifier","mirror","night_camera","colour_detector","qr_scanner","text_scanner","ascii_camera","camera_scanner","motion_capture","stop_motion","gps_camera","ip_camera","device_control","horizontal_length").contains(id);}
 static boolean audioAllowed(String id){return java.util.Arrays.asList("sound_meter","instrument_tuner","microphone","voice_recorder","walkie_talkie","wifi_call").contains(id);}
 public void onRequestPermissionsResult(int code,String[] p,int[] g){
  super.onRequestPermissionsResult(code,p,g);
  long requested=permissionGeneration;if(permissionCode==code)permissionCode=0;
  boolean ok=g.length>0;for(int i:g)if(i!=0)ok=false;
  if(code==41){js("if(typeof finishEntry==='function')finishEntry()");return;}
  if(code==21){PermissionRequest r=pending;pending=null;if(r!=null){if(ok&&visible&&pendingGeneration==toolGeneration&&requested==toolGeneration)r.grant(r.getResources());else r.deny();}return;}
  if(requested!=toolGeneration)return; // A previous tool's grant never starts hardware here.
  if(code==31||code==23){sensorAsk=false;if(ok){if(active)start(false);}else note(code==23?"Activity recognition permission required. Tap Reset to retry.":"Heart sensor permission required. Tap Reset to retry.");return;}
  if(code==22){gpsAsk=false;if(checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")==0){if(active&&gpsWanted)locate();}else{gpsWanted=false;note("Enable precise location for GPS. Tap Start GPS to retry.");}return;}
  if(code==7){if(ok&&mode==-2&&"flashlight".equals(toolId)){torchAfterGrant=true;if(active){torchAfterGrant=false;toggleTorch();}}else note("Camera permission denied");return;}
  if(code==30){if(!ok){btAfterGrant=null;note("Nearby devices permission required");}else if(active)resumeBluetooth();return;}
 }
 void locate(){
  if(!active||!gpsWanted||gpsRegistered)return;
  if(checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")!=0){
   if(gpsAsk&&requestForTool(22,new String[]{"android.permission.ACCESS_COARSE_LOCATION","android.permission.ACCESS_FINE_LOCATION"}))gpsAsk=false;
   else if(!gpsAsk)note("Enable precise location for GPS. Tap Start GPS to retry.");return;
  }
  gpsAsk=false;
  try{
   if(!gps.isProviderEnabled("gps")){note("Enable GPS first");return;}
   gps.requestLocationUpdates("gps",1000,0,listener);gpsRegistered=true;note("Waiting for GPS outdoors…");
  }catch(Exception e){gpsRegistered=false;note("GPS unavailable");}
 }
 void stopGps(){if(gps!=null)try{gps.removeUpdates(listener);}catch(Exception ignored){}gpsRegistered=false;}
 void resumeBluetooth(){String arg=btAfterGrant;btAfterGrant=null;if(arg!=null&&btGeneration==toolGeneration&&"bluetooth_controller".equals(toolId))try{bluetoothAction(arg);}catch(Exception e){note("Bluetooth unavailable");}}
 void bluetoothAction(String arg)throws Exception{
  if(Build.VERSION.SDK_INT>=31&&checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=0){if(requestForTool(30,new String[]{"android.permission.BLUETOOTH_CONNECT"})){btAfterGrant=arg;btGeneration=toolGeneration;}return;}
  android.bluetooth.BluetoothManager mgr=getSystemService(android.bluetooth.BluetoothManager.class);android.bluetooth.BluetoothAdapter ad=mgr==null?null:mgr.getAdapter();
  if(ad==null){note("Bluetooth unavailable");return;}
  if(arg.length()==0){String result="";for(android.bluetooth.BluetoothDevice d:ad.getBondedDevices())result+=d.getName()+" "+d.getAddress()+"\n";note(result.isEmpty()?"No paired devices":result);return;}
  android.bluetooth.BluetoothDevice d=ad.getRemoteDevice(arg.substring(0,17));long token=toolGeneration;new Thread(()->{try(android.bluetooth.BluetoothSocket so=d.createRfcommSocketToServiceRecord(java.util.UUID.fromString("00001101-0000-1000-8000-00805f9b34fb"))){so.connect();if(token!=toolGeneration||!active)return;so.getOutputStream().write(arg.substring(17).getBytes("UTF-8"));runOnUiThread(()->{if(token==toolGeneration)note("Sent");});}catch(Exception e){runOnUiThread(()->{if(token==toolGeneration)note("Serial connection failed");});}}).start();
 }
 void toggleTorch(){
  if(mode!=-2||!active||!"flashlight".equals(toolId))return;
  if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0){requestForTool(7,new String[]{android.Manifest.permission.CAMERA});return;}
  if(lamp!=null){stop();return;}
  try{for(String id:cm.getCameraIdList())if(Boolean.TRUE.equals(cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))){cm.setTorchMode(id,true);lamp=id;note("On");if(Build.VERSION.SDK_INT>=33){Integer max=cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL);if(max!=null&&max>1)js("strength("+max+","+cm.getTorchStrengthLevel(id)+")");}return;}}catch(Exception e){}
  note("Flash unavailable or camera in use.");
 }
 class Bridge {
  @JavascriptInterface public void enterTool(String id){
   if(id==null||!id.matches("[a-z0-9_]{0,80}"))return;toolId=id;long token=++toolGeneration;runOnUiThread(()->{if(token!=toolGeneration)return;gpsWanted=false;gpsAsk=false;sensorAsk=false;torchAfterGrant=false;btAfterGrant=null;stop();mode=0;if(pending!=null&&pendingGeneration!=token){pending.deny();pending=null;}if("file_transfer".equals(id))transfer.enter();else transfer.close();if(id.isEmpty())maybePromptUpdates();});
  }
  @JavascriptInterface public void previewPdf(String request,String b64){pdfPreview.render(request,b64,toolGeneration);}
  @JavascriptInterface public String transferStatus(){return "file_transfer".equals(toolId)?transfer.state():"{}";}
  @JavascriptInterface public void transferAction(String op,String arg){long token=toolGeneration;runOnUiThread(()->{if(token==toolGeneration&&"file_transfer".equals(toolId))transfer.action(op,arg);});}
  @JavascriptInterface public void openUpdates(){runOnUiThread(()->{if(active&&!isFinishing())startActivity(new Intent(Main.this,UpdatesActivity.class));});}
  @JavascriptInterface public void openRecommendation(String id){
   final String url;
   if("edgeswitch".equals(id))url="https://github.com/tbzmike/edgeswitch/releases/latest";
   else if("tebza_ir".equals(id))url="https://github.com/tbzmike/PulseIR/releases/latest";
   else if("smart_s_launcher".equals(id))url="https://github.com/tbzmike/smart-s-launcher/releases/latest";
   else return;
   runOnUiThread(()->{
    if(!active||isFinishing())return;
    try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}
    catch(ActivityNotFoundException|SecurityException ex){Toast.makeText(Main.this,"No browser available",Toast.LENGTH_SHORT).show();}
   });
  }
  @JavascriptInterface public String old(){return getSharedPreferences("state",0).getString("old","null");}
  @JavascriptInterface public boolean dark(){return darkMode();}
  @JavascriptInterface public void bars(boolean dark,boolean black){runOnUiThread(()->{
   int c=android.graphics.Color.parseColor(dark?(black?"#000000":"#10141e"):"#f3f5fa");
   getWindow().getDecorView().setBackgroundColor(c);getWindow().setStatusBarColor(c);getWindow().setNavigationBarColor(c);
   getWindow().getDecorView().setSystemUiVisibility(dark?0:8208);
  });}
  @JavascriptInterface public String info(String type){
   if(type.equals("sensor_inventory")){StringBuilder b=new StringBuilder();for(Sensor s:sm.getSensorList(-1))b.append(s.getName()+" • "+s.getVendor()+"\n");return b.toString();}
   if(type.equals("device_info"))return Build.MANUFACTURER+" "+Build.MODEL+"\nAndroid "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT+"\n"+Build.SUPPORTED_ABIS[0]+"\n"+getResources().getDisplayMetrics().widthPixels+" × "+getResources().getDisplayMetrics().heightPixels+" px\n"+Runtime.getRuntime().availableProcessors()+" CPU cores";
   if(type.equals("network_speed"))return android.net.TrafficStats.getTotalRxBytes()+","+android.net.TrafficStats.getTotalTxBytes();
   if(type.equals("mobile_signal")){try{if(Build.VERSION.SDK_INT>=29){android.telephony.SignalStrength signal=getSystemService(android.telephony.TelephonyManager.class).getSignalStrength();if(signal!=null){String result="Bars "+signal.getLevel()+" / 4";for(android.telephony.CellSignalStrength cell:signal.getCellSignalStrengths())if(cell.getDbm()!=Integer.MAX_VALUE)result+="\n"+cell.getClass().getSimpleName().replace("CellSignalStrength","")+" "+cell.getDbm()+" dBm";return result;}}}catch(Exception ignored){}return "Signal unavailable";}
   if(type.equals("wifi_signal")){android.net.wifi.WifiInfo wi=getApplicationContext().getSystemService(android.net.wifi.WifiManager.class).getConnectionInfo();return wi==null||wi.getRssi()<=-127?"WiFi disconnected":wi.getRssi()+" dBm · "+wi.getFrequency()+" MHz\nLink "+wi.getLinkSpeed()+" Mbps";}
   return "";
  }
  @JavascriptInterface public void action(String op,String arg){long token=toolGeneration;runOnUiThread(()->{
   if(token!=toolGeneration)return;
   if(op.equals("gps")&&java.util.Arrays.asList("gps_speedometer","my_location","path_tracker","gps_camera").contains(toolId)){gpsWanted=true;gpsAsk=true;if(active)locate();return;}
   if(op.equals("gps_stop")){gpsWanted=false;gpsAsk=false;stopGps();return;}
   if(op.equals("bt")&&"bluetooth_controller".equals(toolId)&&!active&&arg.isEmpty()){btAfterGrant=arg;btGeneration=toolGeneration;return;}
   if(!active)return;try{
    if(op.equals("whatsapp_cleaner")&&"whatsapp_storage_cleaner".equals(toolId)){startActivity(new Intent(Main.this,WhatsAppCleanerActivity.class));return;}
    if(op.equals("smart_select")&&"select_text_on_screen".equals(toolId)){startActivity(new Intent(Main.this,SmartSelectActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return;}
    if(op.equals("capture")){if(Build.VERSION.SDK_INT<29)note("Requires Android 10 or later");else startActivityForResult(getSystemService(android.media.projection.MediaProjectionManager.class).createScreenCaptureIntent(),40);}
    if(op.equals("end"))stopService(new Intent(Main.this,Capture.class));
    if(op.equals("power")&&Build.VERSION.SDK_INT>=33&&lamp!=null)cm.turnOnTorchWithStrengthLevel(lamp,Integer.parseInt(arg));
    if(op.equals("speech")){if(speech!=null)speech.shutdown();speech=new android.speech.tts.TextToSpeech(Main.this,k->{if(k==0&&speech!=null&&active)speech.speak(arg,0,null,"text");else note("Speech engine unavailable");});}
    if(op.equals("listen"))startActivityForResult(new Intent("android.speech.action.RECOGNIZE_SPEECH").putExtra("android.speech.extra.LANGUAGE_MODEL","free_form").putExtra("android.speech.extra.PREFER_OFFLINE",true),26);
    if(op.equals("alarm"))startActivity(new Intent("android.intent.action.INSERT").setData(android.provider.CalendarContract.Events.CONTENT_URI).putExtra("title",arg));
    if(op.equals("ir")){
     ConsumerIrManager ir=getSystemService(ConsumerIrManager.class);if(ir==null||!ir.hasIrEmitter()){note("No infrared emitter");return;}
     int bits=(int)Long.parseLong(arg,16);int[] t=new int[67];t[0]=arg.toUpperCase().startsWith("E0E0")?4500:9000;t[1]=4500;for(int j=0;j<32;j++){t[2+j*2]=560;t[3+j*2]=(bits&(1<<(31-j)))==0?560:1690;}t[66]=560;
     ir.transmit(38000,t);note("Sent NEC code "+arg);
    }
    if(op.equals("bt")&&"bluetooth_controller".equals(toolId))bluetoothAction(arg);
   }catch(Exception e){note("Unavailable on this device");}
  });}
  @JavascriptInterface public void exportFile(String name,String mime,String b64){long token=toolGeneration;if(!active||toolId.isEmpty()||b64==null||b64.length()>32000000)return;byte[] bytes;try{bytes=android.util.Base64.decode(b64,0);}catch(Exception e){return;}runOnUiThread(()->{if(!active||token!=toolGeneration||output!=null||isFinishing())return;output=bytes;try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE,name),25);}catch(Exception e){output=null;note("No file picker available");}});}


  @JavascriptInterface public void read(int n){long token=toolGeneration;runOnUiThread(()->{if(token!=toolGeneration||(n==309&&!"horizontal_length".equals(toolId)))return;stop();mode=n;sensorAsk=n>0;if(active)start(true);});}
  @JavascriptInterface public void copy(String t){runOnUiThread(()->{getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Toolbox",t));if(Build.VERSION.SDK_INT<33)Toast.makeText(Main.this,"Copied",0).show();});}
  ComponentName alias(String id){return new ComponentName(Main.this,getPackageName()+".tool."+id);}
  @JavascriptInterface public boolean enabled(String id){return getPackageManager().getComponentEnabledSetting(alias(id))==1;}
  @JavascriptInterface public boolean toggle(String id){
   try{getPackageManager().setComponentEnabledSetting(alias(id),enabled(id)?2:1,PackageManager.DONT_KILL_APP);return enabled(id);}catch(Exception e){return false;}
  }
  @JavascriptInterface public void torch(){long token=toolGeneration;runOnUiThread(()->{if(token==toolGeneration)toggleTorch();});}
 }

 void stop(){stopGps();if(speech!=null){speech.shutdown();speech=null;}
  sm.unregisterListener(this);getWindow().clearFlags(128);if(mode==-3){android.view.WindowManager.LayoutParams p=getWindow().getAttributes();p.screenBrightness=-1;getWindow().setAttributes(p);}
  if(lamp!=null){try{cm.setTorchMode(lamp,false);}catch(Exception e){}lamp=null;note("Off");}
 }
 public void onStart(){super.onStart();if(w!=null)visible=true;}
 public void onPause(){if(w==null){super.onPause();return;}active=false;transfer.pause();stop();if(permissionCode==0&&picker==null&&output==null)js("setToolForeground(false)");else if(permissionCode==0)js("if(liveLifecycle.length||peerVisibility)setToolForeground(false)");super.onPause();}
 public void onStop(){if(w==null){super.onStop();return;}visible=false;transfer.stop();super.onStop();if(picker==null&&output==null)js("setToolForeground(false)");else js("if(liveLifecycle.length||peerVisibility)setToolForeground(false)");}
 public void onResume(){super.onResume();if(w==null)return;active=true;start(false);if(gpsWanted)locate();if(torchAfterGrant){torchAfterGrant=false;toggleTorch();}resumeBluetooth();js("if(typeof setToolForeground==='function')setToolForeground(true)");}
 public void onDestroy(){if(w==null){super.onDestroy();return;}active=false;visible=false;transfer.destroy();stop();if(w!=null){w.destroy();w=null;}super.onDestroy();}
 void start(boolean explicit){
  if(mode==-1){
   Intent i=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
   if(i!=null)note(i.getIntExtra("level",0)*100/Math.max(1,i.getIntExtra("scale",100))+"%  ·  "+i.getIntExtra("temperature",0)/10f+" °C  ·  "+i.getIntExtra("voltage",0)+" mV"+(i.getIntExtra("plugged",0)>0?"  ·  Plugged in":""));return;
  }
  if(mode==-3){getWindow().addFlags(128);android.view.WindowManager.LayoutParams p=getWindow().getAttributes();p.screenBrightness=1;getWindow().setAttributes(p);}
  if(mode<=0)return;
  if(mode==21){if(!getPackageManager().hasSystemFeature("android.hardware.sensor.heartrate")){note("No hardware heart rate sensor");return;}if(checkSelfPermission("android.permission.BODY_SENSORS")!=0){if((sensorAsk||explicit)&&requestForTool(31,new String[]{"android.permission.BODY_SENSORS"}))sensorAsk=false;return;}}
  if(mode==19&&Build.VERSION.SDK_INT>=29&&checkSelfPermission("android.permission.ACTIVITY_RECOGNITION")!=0){if((sensorAsk||explicit)&&requestForTool(23,new String[]{"android.permission.ACTIVITY_RECOGNITION"}))sensorAsk=false;return;}
  sensorAsk=false;sm.unregisterListener(this);Sensor s=sm.getDefaultSensor(mode==209?9:mode%100);
  if(mode==11&&s==null)s=sm.getDefaultSensor(20);
  if(s==null&&(mode==9||mode==109||mode==209||mode==309))s=sm.getDefaultSensor(1);
  if(s==null||!sm.registerListener(this,s,90000)){if(mode==309)js("if(window.horizontalUnavailable)window.horizontalUnavailable()");else note("This sensor is unavailable on your phone.");}
 }
 public void onAccuracyChanged(Sensor s,int a){}
 public void onSensorChanged(SensorEvent e){
  if(!active||mode<=0)return;int type=e.sensor.getType();if(type!=mode%100&&!(mode==11&&type==20)&&!(mode%100==9&&type==1))return;
  float[] v=e.values;double x=v[0],y=v.length>1?v[1]:0,z=v.length>2?v[2]:0;
  if(mode==309){if("horizontal_length".equals(toolId)&&Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z))js("if(window.horizontalSample)window.horizontalSample("+x+","+y+","+z+")");return;}
  int rot=getWindowManager().getDefaultDisplay().getRotation();
  if(mode==11){
   float[] r=new float[9],o=new float[9],a=new float[3];SensorManager.getRotationMatrixFromVector(r,v);
   SensorManager.remapCoordinateSystem(r,new int[]{1,2,129,130}[rot],new int[]{2,129,130,1}[rot],o);
   SensorManager.getOrientation(o,a);x=(Math.toDegrees(a[0])+360)%360;
  }else if(mode==1||mode==9||mode==109||mode==209){for(int j=0;j<rot;j++){double t=x;x=-y;y=t;}}
  js("sample("+mode+","+x+","+y+","+z+","+e.accuracy+")");
 }
}
