package za.co.tebza.toolbox;

import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import java.io.File;
import java.io.IOException;
import java.util.Locale;

/** Native updater. No browser required for download or installation. */
public final class UpdatesActivity extends Activity {
 TextView message,status; Button check,permission,release,download,pause,stop,install; ProgressBar bar;
 boolean checking,installing; final Handler handler=new Handler(Looper.getMainLooper()); boolean resumed;
 final Runnable refresh=new Runnable(){public void run(){if(resumed){render();handler.postDelayed(this,500);}}};
 @Override public void onCreate(Bundle state){super.onCreate(state);
  UpdateWatch.channel(this);UpdateDownload.channel(this);UpdateWatch.ensureScheduled(this);UpdateDownload.clean(this);UpdateDownload.recover(this);
  ScrollView scroll=new ScrollView(this);LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
  int pad=Math.round(20*getResources().getDisplayMetrics().density);layout.setPadding(pad,pad,pad,pad);scroll.addView(layout);
  scroll.setOnApplyWindowInsetsListener((v,in)->{layout.setPadding(pad+in.getSystemWindowInsetLeft(),pad+in.getSystemWindowInsetTop(),pad+in.getSystemWindowInsetRight(),pad+in.getSystemWindowInsetBottom());return in.consumeSystemWindowInsets();});
  TextView title=new TextView(this);title.setText("Tebza Toolbox updates");title.setTextSize(24);layout.addView(title);
  TextView installed=new TextView(this);installed.setText("Installed version: "+UpdateWatch.installed(this));layout.addView(installed);
  Switch toggle=new Switch(this);toggle.setText("Check for updates automatically");toggle.setChecked(UpdateWatch.enabled(this));layout.addView(toggle);
  Switch auto=new Switch(this);auto.setText("Automatically download on unmetered network");auto.setChecked(UpdateDownload.automatic(this));layout.addView(auto);
  TextView explanation=new TextView(this);explanation.setText("Android checks roughly once a day when online and the battery is not low. New versions download in Toolbox on an unmetered connection; you approve installation in Android. No automatic install.");layout.addView(explanation);
  toggle.setOnCheckedChangeListener((b,on)->{UpdateWatch.setEnabled(this,on);if(on)requestNotificationAccess();});
  auto.setOnCheckedChangeListener((b,on)->{UpdateDownload.setAutomatic(this,on);render();});
  permission=button(layout,"Enable update notifications",()->requestNotificationAccess());
  message=new TextView(this);message.setText("Choose Check now to look for the latest stable version.");layout.addView(message);
  check=button(layout,"Check now",()->manualCheck(false));
  status=new TextView(this);status.setTextSize(17);layout.addView(status);
  bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);layout.addView(bar);
  download=button(layout,"Download update",()->requestDownload());
  pause=button(layout,"Pause",()->UpdateDownload.pause(this,false));
  stop=button(layout,"Stop and discard download",()->UpdateDownload.pause(this,true));
  install=button(layout,"Install verified update",()->install());
  release=button(layout,"Open official release page (fallback)",()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(UpdateWatch.RELEASES)).addCategory(Intent.CATEGORY_BROWSABLE));}catch(Exception e){message.setText("No browser available.");}});
  button(layout,"Back to Toolbox",()->finish());
  setContentView(scroll);render();
  ReleaseMetadata.Asset found=UpdateDownload.latest(this);if(found!=null)showResult(found.version);
  if("download".equals(getIntent().getAction())){if(found!=null)requestDownload();else manualCheck(true);}
  if("install".equals(getIntent().getAction()))install();
 }
 Button button(LinearLayout layout,String name,Runnable tap){Button b=new Button(this);b.setText(name);b.setOnClickListener(v->tap.run());layout.addView(b);return b;}
 @Override protected void onResume(){super.onResume();resumed=true;permission.setVisibility(UpdateWatch.canNotify(this)?View.GONE:View.VISIBLE);handler.removeCallbacks(refresh);handler.post(refresh);}
 @Override protected void onPause(){resumed=false;handler.removeCallbacks(refresh);super.onPause();}
 void requestNotificationAccess(){
  if(UpdateWatch.canNotify(this))return;
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0&&shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS"))requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},41);
  else if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0&&!UpdateWatch.prefs(this).getBoolean("permission_requested",false)){
   UpdateWatch.prefs(this).edit().putBoolean("permission_requested",true).apply();requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},41);
  }else{try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}catch(Exception e){message.setText("Enable notifications in Android app settings.");}}
 }
 @Override public void onRequestPermissionsResult(int code,String[] p,int[] grants){super.onRequestPermissionsResult(code,p,grants);permission.setVisibility(UpdateWatch.canNotify(this)?View.GONE:View.VISIBLE);}
 void manualCheck(boolean start){
  if(checking)return;checking=true;check.setEnabled(false);message.setText("Checking…");
  new Thread(()->{ReleaseMetadata.Asset a=null;try{a=UpdateWatch.fetchAsset();}catch(Exception ignored){}final ReleaseMetadata.Asset found=a;runOnUiThread(()->{if(isFinishing()||isDestroyed())return;checking=false;check.setEnabled(true);if(found==null)message.setText("Could not check for updates. Connect to the internet and try again later.");else{UpdateDownload.discovered(this,found,!start);showResult(found.version);if(start)requestDownload();}render();});},"Toolbox-manual-update").start();
 }
 void showResult(String latest){message.setText(ReleasePolicy.isNewer(UpdateWatch.installed(this),latest)?"Update available: version "+latest+". Download and install directly in Toolbox.":"You are up to date (latest stable version: "+latest+").");}
 void requestDownload(){
  if(UpdateDownload.active(UpdateDownload.state(this)))return;
  ReleaseMetadata.Asset current=UpdateDownload.current(this), latest=UpdateDownload.latest(this);
  ReleaseMetadata.Asset a=current!=null&&("paused".equals(UpdateDownload.state(this))||"error".equals(UpdateDownload.state(this)))?current:latest;
  if(a==null){manualCheck(true);return;}
  ConnectivityManager cm=getSystemService(ConnectivityManager.class);Network network=cm.getActiveNetwork();NetworkCapabilities caps=network==null?null:cm.getNetworkCapabilities(network);
  if(caps!=null&&!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)){
   new AlertDialog.Builder(this).setTitle("Metered network").setMessage("This update is "+size(a.size)+". Use this connection, or wait for an unmetered network?").setPositiveButton("Download now",(d,w)->UpdateDownload.request(this,a,true,true)).setNegativeButton("Wait for Wi-Fi",(d,w)->UpdateDownload.request(this,a,false,true)).setNeutralButton("Cancel",null).show();
  }else UpdateDownload.request(this,a,false,true);
  render();
 }
 static String size(long bytes){return String.format(Locale.ROOT,"%.1f MB",bytes/1048576.0);}
 void render(){
  ReleaseMetadata.Asset a=UpdateDownload.current(this),latest=UpdateDownload.latest(this);String s=UpdateDownload.state(this);
  boolean active=UpdateDownload.active(s),ready="ready".equals(s),paused="paused".equals(s),error="error".equals(s);
  boolean newer=latest!=null&&ReleasePolicy.isNewer(UpdateWatch.installed(this),latest.version);
  int pct=a==null?0:(int)Math.min(100,100*UpdateDownload.progress(this)/a.size);
  bar.setVisibility(a!=null?View.VISIBLE:View.GONE);bar.setProgress(pct);
  String detail="";
  if(a!=null){
   detail="Version "+a.version+" · "+size(UpdateDownload.progress(this))+" / "+size(a.size)+" ("+pct+"%)\n";
   if(active)detail+=s.equals("queued")?"Waiting for network and normal battery":s.equals("verifying")?"Verifying package, version and signing certificate…":"Downloading…";
   else if(ready)detail+="Verified and ready to install. Android will ask for confirmation.";
   else if(paused)detail+="Paused. Resume when ready.";
   else if(error)detail+=UpdateDownload.p(this).getString("download_error","Download failed.");
  }else if(newer)detail="Download size: "+size(latest.size);
  status.setText(detail);
  download.setVisibility(!active&&!ready&&(newer||paused||error)?View.VISIBLE:View.GONE);download.setText(paused?"Resume download":error?"Retry download":"Download update");
  pause.setVisibility(active?View.VISIBLE:View.GONE);stop.setVisibility(a!=null?View.VISIBLE:View.GONE);install.setVisibility(ready?View.VISIBLE:View.GONE);install.setEnabled(!installing);
 }
 void install(){
  final ReleaseMetadata.Asset a=UpdateDownload.current(this);if(a==null||!"ready".equals(UpdateDownload.state(this))||installing)return;
  if(!getPackageManager().canRequestPackageInstalls()){
   new AlertDialog.Builder(this).setTitle("Allow Toolbox to install updates").setMessage("Android requires permission to install apps from Toolbox. Enable Allow from this source, return, and tap Install verified update again.").setPositiveButton("Open settings",(d,w)->{try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){message.setText("Install permission is unavailable on this device.");}}).setNegativeButton("Cancel",null).show();return;
  }
  installing=true;render();
  new Thread(()->{String problem=null;try{
   File f=UpdateDownload.ready(this,a);
   UpdateTransfer.verify(a,f,new UpdateTransfer.Control(){public void check()throws IOException{if(!"ready".equals(UpdateDownload.state(UpdatesActivity.this)))throw new IOException("Cancelled");}public void progress(long n){}public String validator(){return "";}public void validator(String v){}});
   UpdateDownload.verifyApk(this,a,f);
  }catch(Exception e){problem="Downloaded APK verification failed. Stop and download again.";}
   final String result=problem;runOnUiThread(()->{installing=false;if(isDestroyed()||isFinishing())return;render();if(result!=null){message.setText(result);return;}if(!"ready".equals(UpdateDownload.state(this))||UpdateDownload.current(this)==null||!a.json().equals(UpdateDownload.current(this).json()))return;
    try{Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(UpdateApkProvider.uri(this),"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);intent.setClipData(ClipData.newRawUri("Verified update",UpdateApkProvider.uri(this)));startActivity(intent);}catch(Exception e){message.setText("Android installer unavailable. Use the official release page as fallback.");}
   });},"Toolbox-install-verify").start();
 }
}
