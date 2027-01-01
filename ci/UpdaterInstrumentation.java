package za.co.tebza.toolbox;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.*;
import java.security.MessageDigest;
import java.util.*;
public final class UpdaterInstrumentation extends Instrumentation{
 Context c;Class<?> watch,down,asset,transfer,provider;
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 @Override public void onCreate(Bundle b){super.onCreate(b);start();}
 Class<?> cl(String n)throws Exception{return c.getClassLoader().loadClass("za.co.tebza.toolbox."+n);}
 Object call(Class<?> cls,String name,Class<?>[] types,Object... a)throws Exception{Method m=cls.getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(null,a);}
 void field(Class<?> cls,String name,Object v)throws Exception{Field f=cls.getDeclaredField(name);f.setAccessible(true);f.set(null,v);}
 String state()throws Exception{return (String)call(down,"state",new Class[]{Context.class},c);}
 byte[] read(String name)throws Exception{try(InputStream in=getContext().getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toByteArray();}}
 String sha(byte[] b)throws Exception{StringBuilder s=new StringBuilder();for(byte x:MessageDigest.getInstance("SHA-256").digest(b))s.append(String.format("%02x",x&255));return s.toString();}
 Object create(String v,byte[] b)throws Exception{
  Constructor<?> ctor=asset.getDeclaredConstructor(String.class,String.class,long.class,String.class);ctor.setAccessible(true);return ctor.newInstance(v,"https://github.com/tbzmike/TebzaToolbox/releases/download/v"+v+"/TebzaToolbox-"+v+".apk",(long)b.length,sha(b));
 }
 String shellOut(String cmd)throws Exception{try(ParcelFileDescriptor fd=getUiAutomation().executeShellCommand(cmd);InputStream in=new FileInputStream(fd.getFileDescriptor());ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}}
 void shell(String cmd)throws Exception{shellOut(cmd);}
 void waitState(String target)throws Exception{for(int i=0;i<200;i++){if(target.equals(state()))return;Thread.sleep(100);}throw new AssertionError("Expected "+target+" got "+state()+" "+c.getSharedPreferences("update_watch",0).getAll());}
 File ready(Object a)throws Exception{return (File)call(down,"ready",new Class[]{Context.class,asset},c,a);}
 File partial(Object a)throws Exception{return (File)call(down,"partial",new Class[]{Context.class,asset},c,a);}
 void rejectArchive(Object a,File f)throws Exception{try{call(down,"verifyApk",new Class[]{Context.class,asset,File.class},c,a,f);throw new AssertionError("Wrong APK accepted");}catch(InvocationTargetException expected){check(expected.getCause() instanceof IOException,"wrong verification exception");}}
 Object proxy(Class<?> cls,InvocationHandler h){return java.lang.reflect.Proxy.newProxyInstance(cls.getClassLoader(),new Class[]{cls},h);}
 void write(File f,byte[] b)throws Exception{f.getParentFile().mkdirs();try(FileOutputStream out=new FileOutputStream(f)){out.write(b);}}
 @Override public void onStart(){Bundle result=new Bundle();try{
  c=getTargetContext();watch=cl("UpdateWatch");down=cl("UpdateDownload");asset=cl("ReleaseMetadata$Asset");transfer=cl("UpdateTransfer");provider=cl("UpdateApkProvider");
  byte[] good=read("next.apk"),wrong=read("wrong.apk"),wrongPackage=read("wrong-package.apk");
  Object offer=create("0.2.22",good);
  check((Boolean)call(down,"automatic",new Class[]{Context.class},c),"automatic default");
  Class<?> fixture=cl("UpdateWatch$Fixture");field(watch,"fixture",proxy(fixture,(p,m,a)->offer));
  Class<?> conn=cl("UpdateTransfer$Connector"),resp=cl("UpdateTransfer$Response");
  java.util.concurrent.atomic.AtomicInteger opens=new java.util.concurrent.atomic.AtomicInteger();
  java.util.concurrent.atomic.AtomicLong resumed=new java.util.concurrent.atomic.AtomicLong();
  java.util.concurrent.atomic.AtomicBoolean slow=new java.util.concurrent.atomic.AtomicBoolean(true);
  field(down,"fixtureConnector",proxy(conn,(p,m,a)->{
   long off=(Long)a[1];opens.incrementAndGet();resumed.set(off);
   return proxy(resp,(q,n,b)->{
    switch(n.getName()){
     case "code":return off==0?200:206;
     case "header":return b[0].equals("ETag")?"\"fixture\"":b[0].equals("Content-Length")?String.valueOf(good.length-off):b[0].equals("Content-Range")?"bytes "+off+"-"+(good.length-1)+"/"+good.length:null;
     case "body":return new ByteArrayInputStream(Arrays.copyOfRange(good,(int)off,good.length)){
      @Override public synchronized int read(byte[] b,int o,int l){if(slow.get())try{Thread.sleep(300);}catch(InterruptedException e){Thread.currentThread().interrupt();return -1;}return super.read(b,o,Math.min(l,1024));}
     };
     default:return null;
    }
   });
  }));
  call(watch,"ensureScheduled",new Class[]{Context.class},c);
  check(c.getSystemService(JobScheduler.class).getPendingJob(624042)!=null,"periodic job");
  shell("cmd jobscheduler run -f "+c.getPackageName()+" 624042");
  for(int i=0;i<100&&"idle".equals(state());i++)Thread.sleep(100);
  JobInfo j=null;for(int i=0;i<100&&j==null;i++){j=c.getSystemService(JobScheduler.class).getPendingJob(624044);if(j==null)Thread.sleep(100);}
  check(j!=null&&j.isPersisted()&&j.isRequireBatteryNotLow(),"download job persisted + battery: "+j+" "+c.getSharedPreferences("update_watch",0).getAll());
  check(j.getNetworkType()==JobInfo.NETWORK_TYPE_UNMETERED,"unmetered default");
  shell("cmd jobscheduler run -f "+c.getPackageName()+" 624044");
  waitState("downloading");
  File part=partial(offer);for(int i=0;i<100&&part.length()<1024;i++)Thread.sleep(100);
  check(part.length()>0&&part.length()<good.length,"partial bytes while downloading");
  runOnMainSync(()->c.sendBroadcast(new Intent().setClassName(c.getPackageName(),c.getPackageName()+".UpdateAction").setAction("pause")));
  waitState("paused");Thread.sleep(700);long saved=part.length();check(saved>0&&saved<good.length,"paused partial retained");
  slow.set(false);
  runOnMainSync(()->{Intent i=new Intent().setClassName(c.getPackageName(),c.getPackageName()+".UpdateAction").setAction("resume");c.sendBroadcast(i);});
  for(int i=0;i<100&&"paused".equals(state());i++)Thread.sleep(100);
  shell("cmd jobscheduler run -f "+c.getPackageName()+" 624044");
  waitState("ready");check(opens.get()>=2&&resumed.get()==saved,"range resumed exact saved offset");
  check(ready(offer).length()==good.length&&!part.exists(),"ready archive atomic rename");
  call(down,"verifyApk",new Class[]{Context.class,asset,File.class},c,offer,ready(offer));
  File reject=new File(c.getFilesDir(),"reject.apk");
  write(reject,wrong);rejectArchive(create("0.2.22",wrong),reject);
  write(reject,wrongPackage);rejectArchive(create("0.2.22",wrongPackage),reject);
  rejectArchive(create("0.2.23",good),ready(offer));reject.delete();
  Uri uri=(Uri)call(provider,"uri",new Class[]{Context.class},c);
  try(InputStream in=c.getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);check(Arrays.equals(good,out.toByteArray()),"Provider exact asset");}
  try{c.getContentResolver().openFileDescriptor(uri,"rw");throw new AssertionError("Write grant exposed");}catch(FileNotFoundException e){}
  shell("appops set "+c.getPackageName()+" REQUEST_INSTALL_PACKAGES allow");
  Activity activity=startActivitySync(new Intent().setClassName(c.getPackageName(),c.getPackageName()+".UpdatesActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  IntentFilter installFilter=new IntentFilter(Intent.ACTION_VIEW);installFilter.addDataType("application/vnd.android.package-archive");installFilter.addDataScheme("content");ActivityMonitor monitor=new ActivityMonitor(installFilter,new ActivityResult(Activity.RESULT_CANCELED,null),true);addMonitor(monitor);
  runOnMainSync(()->{try{Method m=activity.getClass().getDeclaredMethod("install");m.setAccessible(true);m.invoke(activity);}catch(Exception e){throw new RuntimeException(e);}});
  for(int i=0;i<80&&monitor.getHits()==0;i++)Thread.sleep(100);
  check(monitor.getHits()>0,"native install intent dispatched after re-verification");removeMonitor(monitor);
  runOnMainSync(()->{try{Method m=activity.getClass().getDeclaredMethod("install");m.setAccessible(true);m.invoke(activity);}catch(Exception e){throw new RuntimeException(e);}});
  boolean installer=false;for(int i=0;i<100;i++){String dump=shellOut("dumpsys activity activities");if(Arrays.stream(dump.split("\n")).anyMatch(line->(line.contains("topResumedActivity")||line.contains("mResumedActivity"))&&(line.toLowerCase(Locale.ROOT).contains("packageinstaller")||line.toLowerCase(Locale.ROOT).contains("permissioncontroller")))){installer=true;break;}Thread.sleep(200);}
  check(installer,"Android native package installer UI opened");shell("input keyevent KEYCODE_BACK");Thread.sleep(500);
  check(c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName.equals("0.2.21"),"no silent install");
  runOnMainSync(()->activity.finish());
  call(down,"pause",new Class[]{Context.class,boolean.class},c,true);check(state().equals("idle")&&!ready(offer).exists()&&!part.exists(),"stop and cleanup");
  call(down,"discovered",new Class[]{Context.class,asset,boolean.class},c,offer,true);check(state().equals("idle"),"stopped version suppression");
  call(down,"setAutomatic",new Class[]{Context.class,boolean.class},c,false);
  Object later=create("0.2.23",good);call(down,"discovered",new Class[]{Context.class,asset,boolean.class},c,later,true);check(state().equals("idle"),"opt-out respected");
  field(watch,"fixture",null);field(down,"fixtureConnector",null);result.putString("stream","\nPASS Android scheduled discovery, constrained download, pause notification, exact resume, archive signer/package/version rejection, verified provider, native installer intent and no silent update, stop, opt-out\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable e){result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}}
}
