package za.co.tebza.toolbox;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.*;

/** Native, local update preferences and an explicit manual check. */
public final class UpdatesActivity extends Activity {
 TextView message; Button check,permission,release;
 @Override public void onCreate(Bundle state){super.onCreate(state);
  UpdateWatch.channel(this);UpdateWatch.ensureScheduled(this);
  ScrollView scroll=new ScrollView(this);LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
  int pad=Math.round(20*getResources().getDisplayMetrics().density);layout.setPadding(pad,pad,pad,pad);scroll.addView(layout);
  scroll.setOnApplyWindowInsetsListener((v,in)->{layout.setPadding(pad+in.getSystemWindowInsetLeft(),pad+in.getSystemWindowInsetTop(),pad+in.getSystemWindowInsetRight(),pad+in.getSystemWindowInsetBottom());return in.consumeSystemWindowInsets();});
  TextView title=new TextView(this);title.setText("Tebza Toolbox updates");title.setTextSize(24);layout.addView(title);
  TextView installed=new TextView(this);installed.setText("Installed version: "+UpdateWatch.installed(this));layout.addView(installed);
  Switch toggle=new Switch(this);toggle.setText("Check for updates automatically");toggle.setChecked(UpdateWatch.enabled(this));layout.addView(toggle);
  TextView explanation=new TextView(this);explanation.setText("Android checks roughly once a day when online and the battery is not low. Only new stable releases trigger a notification. Updates are never downloaded or installed automatically.");layout.addView(explanation);
  toggle.setOnCheckedChangeListener((b,on)->{UpdateWatch.setEnabled(this,on);if(on)requestNotificationAccess();});
  permission=new Button(this);permission.setText("Enable update notifications");permission.setOnClickListener(v->requestNotificationAccess());layout.addView(permission);
  message=new TextView(this);message.setText("Choose Check now to look for the latest stable version.");layout.addView(message);
  check=new Button(this);check.setText("Check now");check.setOnClickListener(v->manualCheck());layout.addView(check);
  release=new Button(this);release.setText("Open official release page");release.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(UpdateWatch.RELEASES)).addCategory(Intent.CATEGORY_BROWSABLE));}catch(Exception e){message.setText("No browser available.");}});layout.addView(release);
  Button back=new Button(this);back.setText("Back to Toolbox");back.setOnClickListener(v->finish());layout.addView(back);
  setContentView(scroll);
  String version=getIntent().getStringExtra("release");if(ReleasePolicy.isNewer(UpdateWatch.installed(this),version))showResult(version);
 }
 @Override protected void onResume(){super.onResume();permission.setVisibility(UpdateWatch.canNotify(this)?View.GONE:View.VISIBLE);}
 void requestNotificationAccess(){
  if(UpdateWatch.canNotify(this))return;
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0&&shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS"))requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},41);
  else if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0&&!UpdateWatch.prefs(this).getBoolean("permission_requested",false)){
   UpdateWatch.prefs(this).edit().putBoolean("permission_requested",true).apply();requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},41);
  }else{try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}catch(Exception e){message.setText("Enable notifications in Android app settings.");}}
 }
 @Override public void onRequestPermissionsResult(int code,String[] p,int[] grants){super.onRequestPermissionsResult(code,p,grants);permission.setVisibility(UpdateWatch.canNotify(this)?View.GONE:View.VISIBLE);}
 void manualCheck(){check.setEnabled(false);message.setText("Checking…");new Thread(()->{String version=null;try{version=UpdateWatch.fetchLatest();}catch(Exception ignored){}final String found=version;runOnUiThread(()->{if(isFinishing()||isDestroyed())return;check.setEnabled(true);if(found==null)message.setText("Could not check for updates. Connect to the internet and try again later.");else showResult(found);});},"Toolbox-manual-update").start();}
 void showResult(String latest){message.setText(ReleasePolicy.isNewer(UpdateWatch.installed(this),latest)?"Update available: version "+latest+". Open the official release page to download it.":"You are up to date (latest stable version: "+latest+").");}
}
