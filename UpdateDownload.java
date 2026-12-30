package za.co.tebza.toolbox;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.net.*;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

/** One durable Android-constrained job only while a download is requested. */
public final class UpdateDownload extends JobService {
 static final int JOB=624044, NOTICE=624045;
 static final Object LOCK=new Object(), DISK=new Object();
 static final AtomicLong EPOCH=new AtomicLong();
 static final String CHANNEL="update_downloads";
 static SharedPreferences p(Context c){return UpdateWatch.prefs(c);}
 static String state(Context c){return p(c).getString("download_state","idle");}
 static ReleaseMetadata.Asset asset(Context c,String key){try{return ReleaseMetadata.Asset.restore(p(c).getString(key,""));}catch(Exception e){return null;}}
 static ReleaseMetadata.Asset current(Context c){return asset(c,"download_asset");}
 static ReleaseMetadata.Asset latest(Context c){return asset(c,"latest_asset");}
 static File directory(Context c){return new File(c.getFilesDir(),"updates");}
 static File partial(Context c,ReleaseMetadata.Asset a){return new File(directory(c),a.version+".partial.apk");}
 static File ready(Context c,ReleaseMetadata.Asset a){return new File(directory(c),a.version+".apk");}
 static boolean automatic(Context c){return p(c).getBoolean("auto_download",true);}
 static boolean active(String s){return "queued".equals(s)||"downloading".equals(s)||"verifying".equals(s);}
 static void recover(Context c){synchronized(LOCK){if(active(state(c))&&c.getSystemService(JobScheduler.class).getPendingJob(JOB)==null){p(c).edit().putString("download_state","queued").apply();schedule(c,p(c).getBoolean("download_metered",false));}}}
 static long progress(Context c){return p(c).getLong("download_bytes",0);}
 static void clean(Context c){
  synchronized(LOCK){
   ReleaseMetadata.Asset a=current(c);
   if(a!=null&&!ReleasePolicy.isNewer(UpdateWatch.installed(c),a.version)){EPOCH.incrementAndGet();c.getSystemService(JobScheduler.class).cancel(JOB);partial(c,a).delete();ready(c,a).delete();p(c).edit().remove("download_asset").remove("download_state").remove("download_bytes").remove("download_error").remove("download_etag").remove("download_manual").apply();c.getSystemService(NotificationManager.class).cancel(NOTICE);}
   ReleaseMetadata.Asset keep=current(c);File[] files=directory(c).listFiles();if(files!=null)for(File f:files){if(keep==null||(!f.equals(partial(c,keep))&&!f.equals(ready(c,keep))))f.delete();}
  }
 }
 static void discovered(Context c,ReleaseMetadata.Asset a,boolean auto){
  if(!ReleasePolicy.isNewer(UpdateWatch.installed(c),a.version))return;
  synchronized(LOCK){
   ReleaseMetadata.Asset old=latest(c);
   if(old!=null&&ReleasePolicy.compare(old.version,a.version)>0)return;
   p(c).edit().putString("latest_asset",a.json()).apply();
   ReleaseMetadata.Asset x=current(c);
   if(auto&&UpdateWatch.enabled(c)&&automatic(c)&&!a.version.equals(p(c).getString("download_suppressed",""))&&(x==null||(!active(state(c))&&!state(c).equals("ready")&&!state(c).equals("paused")&&!state(c).equals("error"))))request(c,a,false,false);
  }
 }
 static void request(Context c,ReleaseMetadata.Asset a,boolean metered,boolean manual){
  if(a==null||!ReleasePolicy.isNewer(UpdateWatch.installed(c),a.version))return;
  synchronized(LOCK){
   ReleaseMetadata.Asset old=current(c);String s=state(c);
   if(active(s)||("ready".equals(s)&&old!=null&&a.json().equals(old.json())))return;
   if(old!=null&&!old.json().equals(a.json())){partial(c,old).delete();ready(c,old).delete();p(c).edit().remove("download_etag").remove("download_bytes").apply();}
   EPOCH.incrementAndGet();
   p(c).edit().putString("download_asset",a.json()).putString("download_state","queued").putBoolean("download_metered",metered).putBoolean("download_manual",manual).remove("download_error").remove("download_suppressed").putInt("download_attempts",0).commit();
   schedule(c,metered);notice(c);
  }
 }
 static void schedule(Context c,boolean metered){
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);
  JobInfo j=new JobInfo.Builder(JOB,new ComponentName(c,UpdateDownload.class)).setPersisted(true).setRequiredNetworkType(metered?JobInfo.NETWORK_TYPE_ANY:JobInfo.NETWORK_TYPE_UNMETERED).setRequiresBatteryNotLow(true).setBackoffCriteria(30000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build();
  if(scheduler.schedule(j)!=JobScheduler.RESULT_SUCCESS){p(c).edit().putString("download_state","error").putString("download_error","Android could not schedule the download. Retry.").apply();}
 }
 static void setAutomatic(Context c,boolean value){
  synchronized(LOCK){
   p(c).edit().putBoolean("auto_download",value).apply();
   if(!value&&active(state(c))&&!p(c).getBoolean("download_manual",false))pause(c,false);
   if(value){ReleaseMetadata.Asset a=latest(c);if(a!=null&&state(c).equals("idle")){p(c).edit().remove("download_suppressed").apply();discovered(c,a,true);}}
  }
 }
 static void pause(Context c,boolean discard){
  synchronized(LOCK){
   ReleaseMetadata.Asset a=current(c);if(a==null)return;
   EPOCH.incrementAndGet();c.getSystemService(JobScheduler.class).cancel(JOB);
   SharedPreferences.Editor e=p(c).edit().putString("download_suppressed",a.version).putString("download_state",discard?"idle":"paused").remove("download_error");
   if(discard){partial(c,a).delete();ready(c,a).delete();e.remove("download_asset").remove("download_etag").remove("download_bytes");}
   if(!discard)e.putLong("download_bytes",partial(c,a).length());e.commit();if(discard)c.getSystemService(NotificationManager.class).cancel(NOTICE);else notice(c);
  }
 }
 static void channel(Context c){NotificationChannel ch=new NotificationChannel(CHANNEL,"Update downloads",NotificationManager.IMPORTANCE_LOW);ch.setDescription("APK download progress and installation readiness");c.getSystemService(NotificationManager.class).createNotificationChannel(ch);}
 static PendingIntent action(Context c,String action,int id){
  return PendingIntent.getBroadcast(c,id,new Intent(c,UpdateAction.class).setAction(action),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
 }
 static PendingIntent open(Context c,String action,int id){
  return PendingIntent.getActivity(c,id,new Intent(c,UpdatesActivity.class).setAction(action),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
 }
 static void notice(Context c){
  channel(c);NotificationManager nm=c.getSystemService(NotificationManager.class);
  if(!nm.areNotificationsEnabled()||Build.VERSION.SDK_INT>=33&&c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)return;
  ReleaseMetadata.Asset a=current(c);String s=state(c);if(a==null||s.equals("idle"))return;
  long n=progress(c);int pct=(int)Math.min(100,100*n/a.size);
  Notification.Builder b=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.update_notification).setContentTitle("Tebza Toolbox "+a.version).setContentIntent(open(c,"updates",NOTICE)).setOnlyAlertOnce(true).setOngoing(false).setAutoCancel(!active(s));
  if(active(s)){b.setProgress(100,pct,false).setContentText(s.equals("queued")?"Waiting for "+(p(c).getBoolean("download_metered",false)?"network":"unmetered network")+" and sufficient battery":s.equals("verifying")?"Verifying APK…":"Downloading "+pct+"%");b.addAction(0,"Pause",action(c,"pause",1));}
  else if(s.equals("ready")){b.setContentText("Verified update ready to install").addAction(0,"Install",open(c,"install",2));}
  else {b.setContentText(s.equals("paused")?"Paused · "+pct+"%":p(c).getString("download_error","Download interrupted")).addAction(0,s.equals("paused")?"Resume":"Retry",action(c,"resume",3));}
  b.addAction(0,"Stop",action(c,"stop",4));nm.notify(NOTICE,b.build());
 }
 static void verifyApk(Context c,ReleaseMetadata.Asset a,File f)throws Exception{
  PackageManager pm=c.getPackageManager();
  int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
  PackageInfo local=pm.getPackageInfo(c.getPackageName(),flags), apk=pm.getPackageArchiveInfo(f.getAbsolutePath(),flags);
  if(apk==null||!local.packageName.equals(apk.packageName)||!a.version.equals(apk.versionName)||!ReleasePolicy.isNewer(local.versionName,apk.versionName))throw new UpdateTransfer.Invalid("APK package or version is not the advertised update.");
  long current=Build.VERSION.SDK_INT>=28?local.getLongVersionCode():local.versionCode, offered=Build.VERSION.SDK_INT>=28?apk.getLongVersionCode():apk.versionCode;
  if(offered<=current)throw new UpdateTransfer.Invalid("APK version code does not upgrade this installation.");
  Signature[] orig=Build.VERSION.SDK_INT>=28&&local.signingInfo!=null?local.signingInfo.getApkContentsSigners():local.signatures, incoming=Build.VERSION.SDK_INT>=28&&apk.signingInfo!=null?apk.signingInfo.getApkContentsSigners():apk.signatures;
  if(orig==null||incoming==null||orig.length==0||!new java.util.HashSet<>(Arrays.asList(orig)).equals(new java.util.HashSet<>(Arrays.asList(incoming))))throw new UpdateTransfer.Invalid("APK signing certificate does not match the installed app.");
 }
 private Thread worker;private long ticket;
 // In-process instrumentation seam; no intent, exported control or runtime settings expose it.
 static volatile UpdateTransfer.Connector fixtureConnector;
 @Override public boolean onStartJob(JobParameters job){
  synchronized(LOCK){
   ReleaseMetadata.Asset a=current(this);if(a==null||!active(state(this)))return false;
   ticket=EPOCH.incrementAndGet();final long run=ticket;
   p(this).edit().putString("download_state","downloading").apply();notice(this);
   final boolean metered=p(this).getBoolean("download_metered",false);
   final ConnectivityManager cm=getSystemService(ConnectivityManager.class);
   Network assigned=Build.VERSION.SDK_INT>=28?job.getNetwork():null;
   final Network network=assigned==null?cm.getActiveNetwork():assigned;
   worker=new Thread(()->{
    boolean retry=false;
    synchronized(DISK){
     UpdateTransfer.Control ctl=new UpdateTransfer.Control(){
      long last=0;
      public void check()throws IOException{if(run!=EPOCH.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException();if(!metered){NetworkCapabilities caps=network==null?null:cm.getNetworkCapabilities(network);if(caps==null||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))throw new IOException("Waiting for unmetered network");}}
      public String validator(){return p(UpdateDownload.this).getString("download_etag","");}
      public void validator(String v){synchronized(LOCK){if(run==EPOCH.get())p(UpdateDownload.this).edit().putString("download_etag",v).commit();}}
      public void progress(long n){synchronized(LOCK){if(run!=EPOCH.get())return;long now=SystemClock.elapsedRealtime();if(n==a.size||now-last>=400){last=now;p(UpdateDownload.this).edit().putLong("download_bytes",n).apply();notice(UpdateDownload.this);}}}
     };
     try{
      ctl.check();File folder=directory(this);if(!folder.exists()&&!folder.mkdirs())throw new IOException("Cannot create private update storage.");
      File part=partial(this,a);if(folder.getUsableSpace()<Math.max(0,a.size-part.length())+1048576)throw new UpdateTransfer.Invalid("Not enough free storage for the update.");
      UpdateTransfer.Connector connector=fixtureConnector;
      if(connector==null)connector=network!=null?UpdateTransfer.https(a.url,network::openConnection):UpdateTransfer.https(a.url);
      UpdateTransfer.copy(a,part,ctl,connector);ctl.check();
      synchronized(LOCK){ctl.check();p(this).edit().putString("download_state","verifying").apply();notice(this);}
      UpdateTransfer.verify(a,part,ctl);verifyApk(this,a,part);
      synchronized(LOCK){ctl.check();if(!part.renameTo(ready(this,a)))throw new IOException("Could not finish verified download.");p(this).edit().putString("download_state","ready").putLong("download_bytes",a.size).remove("download_etag").commit();getSystemService(NotificationManager.class).cancel(UpdateWatch.NOTIFICATION);notice(this);}
     }catch(Exception error){
      synchronized(LOCK){if(run==EPOCH.get()){if(error instanceof UpdateTransfer.Invalid){partial(this,a).delete();ready(this,a).delete();p(this).edit().remove("download_etag").putLong("download_bytes",0).apply();}String detail=error instanceof UpdateTransfer.Invalid?error.getMessage():"Download interrupted. Check connection/storage and retry.";int attempts=p(this).getInt("download_attempts",0)+1;retry=!(error instanceof UpdateTransfer.Invalid)&&attempts<3;p(this).edit().putString("download_state",retry?"queued":"error").putString("download_error",detail).putInt("download_attempts",attempts).apply();notice(this);}}
     }
    }
    synchronized(LOCK){ReleaseMetadata.Asset current=current(this);if(run!=EPOCH.get()&&(current==null||!current.version.equals(a.version)))partial(this,a).delete();}
    final boolean reschedule=retry;new Handler(Looper.getMainLooper()).post(()->{if(run==ticket&&run==EPOCH.get()){worker=null;jobFinished(job,reschedule);}});
   },"Toolbox-download");worker.start();return true;
  }
 }
 @Override public boolean onStopJob(JobParameters job){
  synchronized(LOCK){boolean retry=ticket==EPOCH.get()&&active(state(this));if(retry){EPOCH.incrementAndGet();ReleaseMetadata.Asset a=current(this);p(this).edit().putString("download_state","queued").putLong("download_bytes",a==null?0:partial(this,a).length()).apply();notice(this);}if(worker!=null)worker.interrupt();worker=null;return retry;}
 }
}
