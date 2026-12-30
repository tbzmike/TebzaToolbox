package za.co.tebza.toolbox;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** No persistent process: one network-constrained job per day, managed by Android. */
public final class UpdateWatch extends JobService {
 static final String RELEASES="https://github.com/tbzmike/TebzaToolbox/releases/latest";
 static final String API="https://api.github.com/repos/tbzmike/TebzaToolbox/releases/latest";
 static final String CHANNEL="app_updates";
 static final int JOB=624042, NOTIFICATION=624043;
 static final long PERIOD=TimeUnit.HOURS.toMillis(24);
 static final Object LOCK=new Object();
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("update_watch",Context.MODE_PRIVATE);}
 static boolean enabled(Context c){return prefs(c).getBoolean("enabled",true);}
 static String installed(Context c){try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(PackageManager.NameNotFoundException e){return "";}}
 static void ensureScheduled(Context c){
  JobScheduler s=c.getSystemService(JobScheduler.class);if(s==null)return;
  if(!enabled(c)){s.cancel(JOB);return;}
  if(s.getPendingJob(JOB)!=null)return; // Never reset the 24-hour clock when the panel opens.
  JobInfo info=new JobInfo.Builder(JOB,new ComponentName(c,UpdateWatch.class))
   .setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
   .setRequiresBatteryNotLow(true).setPeriodic(PERIOD,TimeUnit.HOURS.toMillis(4)).build();
  s.schedule(info);
 }
 static void setEnabled(Context c,boolean value){
  synchronized(LOCK){prefs(c).edit().putBoolean("enabled",value).apply();if(!value){c.getSystemService(NotificationManager.class).cancel(NOTIFICATION);if(UpdateDownload.active(UpdateDownload.state(c))&&!UpdateDownload.p(c).getBoolean("download_manual",false))UpdateDownload.pause(c,false);}}
  ensureScheduled(c);
 }
 static void channel(Context c){
  NotificationChannel n=new NotificationChannel(CHANNEL,"App updates",NotificationManager.IMPORTANCE_DEFAULT);
  n.setDescription("Notifications when a new stable version of Tebza Toolbox is available");
  c.getSystemService(NotificationManager.class).createNotificationChannel(n);
 }
 static boolean canNotify(Context c){
  if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)return false;
  NotificationManager n=c.getSystemService(NotificationManager.class);
  if(n==null||!n.areNotificationsEnabled())return false;
  NotificationChannel ch=n.getNotificationChannel(CHANNEL);
  return ch!=null&&ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
 }
 /** Fetch a small response from the one official repository. No redirects, credentials, downloads or automatic install. */
 interface Fixture { ReleaseMetadata.Asset fetch() throws Exception; }
 static volatile Fixture fixture; // In-process instrumentation only.
 static ReleaseMetadata.Asset fetchAsset() throws Exception {
  Fixture test=fixture;if(test!=null)return test.fetch();
  HttpsURLConnection h=(HttpsURLConnection)new URL(API).openConnection();
  h.setInstanceFollowRedirects(false);h.setConnectTimeout(12000);h.setReadTimeout(12000);
  h.setRequestProperty("Accept","application/vnd.github+json");h.setRequestProperty("User-Agent","TebzaToolbox-update-check");
  try{
   if(h.getResponseCode()!=200)throw new IOException("Release check unavailable");
   ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buf=new byte[4096];
   try(InputStream in=h.getInputStream()){
    int count;while((count=in.read(buf))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if(data.size()+count>262144)throw new IOException("Release response too large");data.write(buf,0,count);}
   }
   return ReleaseMetadata.asset(new String(data.toByteArray(),StandardCharsets.UTF_8));
  }finally{h.disconnect();}
 }
 static String fetchLatest() throws Exception{return fetchAsset().version;}
 static void notifyIfNew(Context c,String latest){
  synchronized(LOCK){
   channel(c);
   SharedPreferences p=prefs(c);
   if(!ReleasePolicy.shouldNotify(installed(c),latest,p.getString("notified",null),enabled(c),canNotify(c)))return;
   Intent intent=new Intent(c,UpdatesActivity.class).putExtra("release",latest);
   PendingIntent tap=PendingIntent.getActivity(c,NOTIFICATION,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
   Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.update_notification)
     .setContentTitle("Tebza Toolbox update available").setContentText("Version "+latest+" is available. Download in Toolbox.")
     .setContentIntent(tap).addAction(0,"Download",UpdateDownload.open(c,"download",NOTIFICATION+1)).setAutoCancel(true).build();
   try{c.getSystemService(NotificationManager.class).notify(NOTIFICATION,n);p.edit().putString("notified",latest).commit();}catch(RuntimeException ignored){}
  }
 }
 // Work lives only for this scheduled check. A stopped or cancelled job cannot post later.
 private Thread worker; private long generation;
 @Override public boolean onStartJob(JobParameters parameters){
  if(!enabled(this))return false;
  long ticket=++generation; Handler main=new Handler(Looper.getMainLooper());
  worker=new Thread(()->{
   ReleaseMetadata.Asset latest=null;try{latest=fetchAsset();}catch(Exception ignored){}
   final ReleaseMetadata.Asset result=latest;
   main.post(()->{if(ticket!=generation)return;worker=null;if(result!=null){UpdateDownload.clean(this);UpdateDownload.discovered(this,result,true);notifyIfNew(this,result.version);}jobFinished(parameters,false);});
  },"Toolbox-update");worker.start();return true;
 }
 @Override public boolean onStopJob(JobParameters p){generation++;if(worker!=null)worker.interrupt();worker=null;return false;}
}
