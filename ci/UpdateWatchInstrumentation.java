package za.co.tebza.toolbox;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
import java.lang.reflect.*;
import java.util.concurrent.TimeUnit;
public final class UpdateWatchInstrumentation extends Instrumentation{
 @Override public void onCreate(Bundle arguments){super.onCreate(arguments);start();}
 static void check(boolean result,String label){if(!result)throw new AssertionError(label);}
 Object call(Context c,String name,Class<?>[] types,Object... args)throws Exception{Class<?> k=c.getClassLoader().loadClass("za.co.tebza.toolbox.UpdateWatch");Method m=k.getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(null,args);}
 void notifyVersion(Context c,String version)throws Exception{call(c,"notifyIfNew",new Class[]{Context.class,String.class},c,version);}
 void enabled(Context c,boolean enabled)throws Exception{call(c,"setEnabled",new Class[]{Context.class,boolean.class},c,enabled);}
 @Override public void onStart(){Bundle result=new Bundle();try{
  Context c=getTargetContext();SharedPreferences p=c.getSharedPreferences("update_watch",0);p.edit().clear().commit();
  NotificationManager n=c.getSystemService(NotificationManager.class);n.cancel(624043);
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);call(c,"channel",new Class[]{Context.class},c);call(c,"ensureScheduled",new Class[]{Context.class},c);
  JobInfo job=scheduler.getPendingJob(624042);check(job!=null,"default job missing");
  check(job.isPersisted()&&job.isPeriodic()&&job.isRequireBatteryNotLow()&&job.getIntervalMillis()==TimeUnit.HOURS.toMillis(24),"job constraints wrong");check(job.getRequiredNetwork()!=null,"job missing network");
  notifyVersion(c,"0.2.4");check(n.getActiveNotifications().length==0,"same version notified");
  notifyVersion(c,"0.2.5-beta1");check(n.getActiveNotifications().length==0,"prerelease notified");
  notifyVersion(c,"0.2.5");Thread.sleep(400);check(n.getActiveNotifications().length==1,"new version not notified");
  check(n.getActiveNotifications()[0].getNotification().extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("0.2.5"),"notification text");
  check(n.getActiveNotifications()[0].getNotification().contentIntent!=null,"tap missing");
  n.cancel(624043);Thread.sleep(300);notifyVersion(c,"0.2.5");check(n.getActiveNotifications().length==0,"duplicate notification");
  notifyVersion(c,"0.2.6");Thread.sleep(400);check(n.getActiveNotifications().length==1,"subsequent update missing");
  enabled(c,false);Thread.sleep(300);check(scheduler.getPendingJob(624042)==null,"job not cancelled");check(n.getActiveNotifications().length==0,"notification not cancelled");
  notifyVersion(c,"0.2.7");check(n.getActiveNotifications().length==0,"disabled watch notified");
  enabled(c,true);check(scheduler.getPendingJob(624042)!=null,"job not rescheduled");
  notifyVersion(c,"0.2.7");Thread.sleep(400);check(n.getActiveNotifications().length==1,"new version after enable missing");
  result.putString("stream","\nPASS: Android scheduler, stable updates, one notification/version, disabled/cancel and on-again\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable e){result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}}
}
