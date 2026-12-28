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
 WebView w; SensorManager sm; CameraManager cm; String lamp; int mode; boolean active,asked;
 void js(String s){if(w!=null)w.evaluateJavascript(s,null);}
 void note(String s){js("notice("+JSONObject.quote(s)+")");}
 public void onCreate(Bundle b){
  super.onCreate(b);
  UpdateWatch.channel(this);UpdateWatch.ensureScheduled(this);
  if(Build.VERSION.SDK_INT>=33&&UpdateWatch.enabled(this)&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0&&!UpdateWatch.prefs(this).getBoolean("permission_requested",false)){
   UpdateWatch.prefs(this).edit().putBoolean("permission_requested",true).apply();requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},41);
  }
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
  Intent i=getIntent();String c=i.getComponent().getClassName(),id="";
  if(c.startsWith(getPackageName()+".tool."))id=c.substring(c.lastIndexOf('.')+1);
  else if(i.getData()!=null && "tebzatools".equals(i.getScheme()) && "open".equals(i.getData().getHost()))id=i.getData().getLastPathSegment();
  js("openTool("+JSONObject.quote(id)+")");
 }
 public void onBackPressed(){w.evaluateJavascript("!!window.current||!!window.moreAppsOpen",r->{if("true".equals(r))js("window.moreAppsOpen?home():window.colourBack?colourBack():home()");else finish();});}
 
 android.location.LocationManager gps;
 android.location.LocationListener listener=new android.location.LocationListener(){
  public void onLocationChanged(android.location.Location l){if(active)js("positionUpdate("+l.getLatitude()+","+l.getLongitude()+","+l.getAccuracy()+","+(l.hasSpeed()?l.getSpeed()*3.6:"null")+","+(l.hasAltitude()?l.getAltitude():"null")+")");}
  public void onProviderDisabled(String n){note("Turn on location services");}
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
    if(!active||!"toolbox.invalid".equals(r.getOrigin().getHost())||pending!=null){r.deny();return;}
    java.util.ArrayList<String> list=new java.util.ArrayList<>();
    for(String s:r.getResources()){
     String p=s.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE)?"android.permission.CAMERA":s.equals(PermissionRequest.RESOURCE_AUDIO_CAPTURE)?"android.permission.RECORD_AUDIO":null;
     if(p==null){r.deny();return;}if(checkSelfPermission(p)!=0)list.add(p);
    }
    if(list.size()==0)r.grant(r.getResources());else{pending=r;requestPermissions(list.toArray(new String[0]),21);}
   }
   public void onPermissionRequestCanceled(PermissionRequest p){if(p==pending)pending=null;}
   public boolean onShowFileChooser(WebView view,ValueCallback<android.net.Uri[]> cb,FileChooserParams f){
    if(picker!=null)picker.onReceiveValue(null);picker=cb;
    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,f.getMode()==1);
    try{startActivityForResult(i,24);}catch(Exception e){picker=null;cb.onReceiveValue(null);}return true;
   }
  });
 }
 public void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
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
 public void onRequestPermissionsResult(int code,String[] p,int[] g){
  if(code==41){super.onRequestPermissionsResult(code,p,g);return;}
  boolean ok=g.length>0;for(int i:g)if(i!=0)ok=false;
  if(code==21&&pending!=null){PermissionRequest r=pending;pending=null;if(ok)r.grant(r.getResources());else r.deny();return;}
  if(code==31&&ok){mode=21;start();return;}if(code==22){if(checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")==0)locate();else note("Enable precise location for GPS");return;}
  if(code==23){if(ok){sm.unregisterListener(this);start();}else{mode=0;note("Activity recognition permission required");}return;}
  note(ok?"Ready · tap again":"Permission denied");
 }
 void locate(){
  if(checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")!=0){requestPermissions(new String[]{"android.permission.ACCESS_COARSE_LOCATION","android.permission.ACCESS_FINE_LOCATION"},22);return;}
  try{if(!gps.isProviderEnabled("gps")){note("Enable GPS first");return;}gps.requestLocationUpdates("gps",1000,0,listener);note("Waiting for GPS outdoors…");}catch(Exception e){note("GPS unavailable");}
 }
 class Bridge {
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
  @JavascriptInterface public void action(String op,String arg){runOnUiThread(()->{
   try{
    if(op.equals("capture")){if(Build.VERSION.SDK_INT<29)note("Requires Android 10 or later");else startActivityForResult(getSystemService(android.media.projection.MediaProjectionManager.class).createScreenCaptureIntent(),40);}
    if(op.equals("end"))stopService(new Intent(Main.this,Capture.class));
    if(op.equals("power")&&Build.VERSION.SDK_INT>=33&&lamp!=null)cm.turnOnTorchWithStrengthLevel(lamp,Integer.parseInt(arg));if(op.equals("gps"))locate();
    if(op.equals("speech")){if(speech!=null)speech.shutdown();speech=new android.speech.tts.TextToSpeech(Main.this,k->{if(k==0&&speech!=null&&active)speech.speak(arg,0,null,"text");else note("Speech engine unavailable");});}
    if(op.equals("listen"))startActivityForResult(new Intent("android.speech.action.RECOGNIZE_SPEECH").putExtra("android.speech.extra.LANGUAGE_MODEL","free_form").putExtra("android.speech.extra.PREFER_OFFLINE",true),26);
    if(op.equals("alarm"))startActivity(new Intent("android.intent.action.INSERT").setData(android.provider.CalendarContract.Events.CONTENT_URI).putExtra("title",arg));
    if(op.equals("ir")){
     ConsumerIrManager ir=getSystemService(ConsumerIrManager.class);if(ir==null||!ir.hasIrEmitter()){note("No infrared emitter");return;}
     int bits=(int)Long.parseLong(arg,16);int[] t=new int[67];t[0]=arg.toUpperCase().startsWith("E0E0")?4500:9000;t[1]=4500;for(int j=0;j<32;j++){t[2+j*2]=560;t[3+j*2]=(bits&(1<<(31-j)))==0?560:1690;}t[66]=560;
     ir.transmit(38000,t);note("Sent NEC code "+arg);
    }
    if(op.equals("bt"))bluetooth(arg);
   }catch(Exception e){note("Unavailable on this device");}
  });}
  void bluetooth(String arg)throws Exception{
   if(Build.VERSION.SDK_INT>=31&&checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=0){requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"},30);return;}
   android.bluetooth.BluetoothAdapter ad=getSystemService(android.bluetooth.BluetoothManager.class).getAdapter();
   if(arg.length()==0){String s="";for(android.bluetooth.BluetoothDevice d:ad.getBondedDevices())s+=d.getName()+" "+d.getAddress()+"\n";note(s.isEmpty()?"No paired devices":s);return;}
   android.bluetooth.BluetoothDevice d=ad.getRemoteDevice(arg.substring(0,17));new Thread(()->{try(android.bluetooth.BluetoothSocket so=d.createRfcommSocketToServiceRecord(java.util.UUID.fromString("00001101-0000-1000-8000-00805f9b34fb"))){so.connect();so.getOutputStream().write(arg.substring(17).getBytes("UTF-8"));runOnUiThread(()->note("Sent"));}catch(Exception e){runOnUiThread(()->note("Serial connection failed"));}}).start();
  }
  @JavascriptInterface public void exportFile(String name,String mime,String b64){byte[] bytes=android.util.Base64.decode(b64,0);runOnUiThread(()->{output=bytes;startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE,name),25);});}


  @JavascriptInterface public void read(int n){runOnUiThread(()->{stop();mode=n;if(active)start();});}
  @JavascriptInterface public void copy(String t){runOnUiThread(()->{getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Toolbox",t));if(Build.VERSION.SDK_INT<33)Toast.makeText(Main.this,"Copied",0).show();});}
  ComponentName alias(String id){return new ComponentName(Main.this,getPackageName()+".tool."+id);}
  @JavascriptInterface public boolean enabled(String id){return getPackageManager().getComponentEnabledSetting(alias(id))==1;}
  @JavascriptInterface public boolean toggle(String id){
   try{getPackageManager().setComponentEnabledSetting(alias(id),enabled(id)?2:1,PackageManager.DONT_KILL_APP);return enabled(id);}catch(Exception e){return false;}
  }
  @JavascriptInterface public void torch(){runOnUiThread(()->{
   if(mode!=-2||!active)return;
   if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0){requestPermissions(new String[]{android.Manifest.permission.CAMERA},7);return;}
   if(lamp!=null){stop();return;}
   try{for(String id:cm.getCameraIdList())if(Boolean.TRUE.equals(cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))){cm.setTorchMode(id,true);lamp=id;note("On");if(Build.VERSION.SDK_INT>=33){Integer max=cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL);if(max!=null&&max>1)js("strength("+max+","+cm.getTorchStrengthLevel(id)+")");}return;}}catch(Exception e){}
   note("Flash unavailable or camera in use.");
  });}
 }

 void stop(){if(gps!=null)gps.removeUpdates(listener);if(speech!=null){speech.shutdown();speech=null;}
  sm.unregisterListener(this);getWindow().clearFlags(128);if(mode==-3){android.view.WindowManager.LayoutParams p=getWindow().getAttributes();p.screenBrightness=-1;getWindow().setAttributes(p);}
  if(lamp!=null){try{cm.setTorchMode(lamp,false);}catch(Exception e){}lamp=null;note("Off");}
 }
 public void onPause(){active=false;stop();super.onPause();}
 public void onStop(){super.onStop();if(picker==null&&output==null&&pending==null)js("stopMedia()");}
 public void onResume(){super.onResume();active=true;js("if(typeof peerVisibility==='function')peerVisibility(false)");start();}
 public void onDestroy(){stop();w.destroy();w=null;super.onDestroy();}
 void start(){
  if(mode==-1){
   Intent i=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
   if(i!=null)note(i.getIntExtra("level",0)*100/Math.max(1,i.getIntExtra("scale",100))+"%  ·  "+i.getIntExtra("temperature",0)/10f+" °C  ·  "+i.getIntExtra("voltage",0)+" mV"+(i.getIntExtra("plugged",0)>0?"  ·  Plugged in":""));return;
  }
  if(mode==-3){getWindow().addFlags(128);android.view.WindowManager.LayoutParams p=getWindow().getAttributes();p.screenBrightness=1;getWindow().setAttributes(p);}
  if(mode<=0)return;
  if(mode==21){if(!getPackageManager().hasSystemFeature("android.hardware.sensor.heartrate")){note("No hardware heart rate sensor");return;}if(checkSelfPermission("android.permission.BODY_SENSORS")!=0){mode=0;requestPermissions(new String[]{"android.permission.BODY_SENSORS"},31);return;}}
  if(mode==19&&Build.VERSION.SDK_INT>=29&&checkSelfPermission("android.permission.ACTIVITY_RECOGNITION")!=0){if(!asked){asked=true;requestPermissions(new String[]{"android.permission.ACTIVITY_RECOGNITION"},23);}else note("Enable physical activity permission");return;}
  Sensor s=sm.getDefaultSensor(mode==209?9:mode%100);
  if(mode==11&&s==null)s=sm.getDefaultSensor(20);
  if(s==null&&(mode==9||mode==109||mode==209))s=sm.getDefaultSensor(1);
  if(s==null||!sm.registerListener(this,s,90000))note("This sensor is unavailable on your phone.");
 }
 public void onAccuracyChanged(Sensor s,int a){}
 public void onSensorChanged(SensorEvent e){
  if(!active||mode<=0)return;int type=e.sensor.getType();if(type!=mode%100&&!(mode==11&&type==20)&&!(mode%100==9&&type==1))return;
  float[] v=e.values;double x=v[0],y=v.length>1?v[1]:0,z=v.length>2?v[2]:0;
  int rot=getWindowManager().getDefaultDisplay().getRotation();
  if(mode==11){
   float[] r=new float[9],o=new float[9],a=new float[3];SensorManager.getRotationMatrixFromVector(r,v);
   SensorManager.remapCoordinateSystem(r,new int[]{1,2,129,130}[rot],new int[]{2,129,130,1}[rot],o);
   SensorManager.getOrientation(o,a);x=(Math.toDegrees(a[0])+360)%360;
  }else if(mode==1||mode==9||mode==109||mode==209){for(int j=0;j<rot;j++){double t=x;x=-y;y=t;}}
  js("sample("+mode+","+x+","+y+","+z+","+e.accuracy+")");
 }
}
