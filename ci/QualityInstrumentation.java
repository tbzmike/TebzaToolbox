package za.co.tebza.toolbox;
import android.app.*;
import android.content.*;
import android.app.job.*;
import android.net.Uri;
import android.os.*;
import android.webkit.WebView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.*;
public final class QualityInstrumentation extends Instrumentation{
 Activity app;WebView web;
 @Override public void onCreate(Bundle arguments){super.onCreate(arguments);start();}
 static void check(boolean pass,String label){if(!pass)throw new AssertionError(label);}
 Object field(String name)throws Exception{Field f=app.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(app);}
 String js(String s)throws Exception{
  CountDownLatch l=new CountDownLatch(1);String[] result={null};
  runOnMainSync(()->web.evaluateJavascript(s,r->{result[0]=r;l.countDown();}));
  if(!l.await(8,TimeUnit.SECONDS))throw new AssertionError("WebView evaluation timed out: "+s);return result[0];
 }
 void waitJs(String expr)throws Exception{
  for(int i=0;i<100;i++){if("true".equals(js(expr)))return;Thread.sleep(100);}
  throw new AssertionError("Timed out: "+expr+" status="+js("document.getElementById('answer')?.textContent"));
 }
 void open(String id)throws Exception{js("openTool('"+id+"')");waitJs("current.id==='"+id+"'");}
 void waitNative(String name,Object expected)throws Exception{for(int i=0;i<70;i++){if(expected.equals(field(name)))return;Thread.sleep(100);}throw new AssertionError(name+" expected "+expected+" got "+field(name));}
 void stopNativeGps()throws Exception{Method m=app.getClass().getDeclaredMethod("stopGps");m.setAccessible(true);runOnMainSync(()->{try{m.invoke(app);}catch(Exception e){throw new RuntimeException(e);}});}
 @Override public void onStart(){Bundle result=new Bundle();try{
  Context c=getTargetContext();Intent launch=new Intent(Intent.ACTION_VIEW,Uri.parse("tebzatools://open/calculator")).setClassName(c.getPackageName(),c.getPackageName()+".Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  app=startActivitySync(launch);web=(WebView)field("w");waitJs("current?.id==='calculator'");
  js("$('val').value='200*15%';$('val').dispatchEvent(new KeyboardEvent('keydown',{key:'Enter'}))");
  waitJs("$('answer').textContent==='200*15% = 30'");
  js("$('val').value='1/0';$('val').dispatchEvent(new KeyboardEvent('keydown',{key:'Enter'}))");
  waitJs("$('answer').textContent==='Check expression'");
  check("true".equals(js("JSON.parse(localStorage.sums).length===1")),"failed calculation polluted history");
  open("slope");js("(()=>{let i=$('body').querySelectorAll('input');i[0].value=-2;i[1].value=4;$('body').oninput()})()");
  waitJs("$('answer').textContent.includes('-50')");
  open("ohms_law");js("(()=>{let i=$('body').querySelectorAll('input');i[0].value=100;i[1].value=0;$('body').oninput()})()");
  waitJs("$('answer').textContent==='Check values'");
  open("word_count");waitJs("$('answer').textContent.includes('0 words')");
  open("path_tracker");waitNative("gpsRegistered",true);js("$('gpsStop').click()");waitNative("gpsRegistered",false);
  js("$('gpsStart').click()");waitNative("gpsRegistered",true);stopNativeGps();waitNative("gpsRegistered",false);
  js("live.distance=0;live.path=[];live.segment=0;lastGPS=null;positionUpdate(-25,28,3,0,null);positionUpdate(-25.0001,28,3,0,null);window.dist=live.distance;$('gpsStop').click();positionUpdate(-25.01,28,3,0,null);$('gpsStart').click()");
  waitNative("gpsRegistered",true);stopNativeGps();waitNative("gpsRegistered",false);
  js("lastGPS=null;positionUpdate(-25.02,28,3,0,null);positionUpdate(-25.03,28,80,0,null);positionUpdate(-25.04,28,3,0,null)");
  check("true".equals(js("dist>10&&dist<12&&Math.abs(live.distance-dist)<.00001&&live.path.map(p=>p[2]).join(',')==='1,1,2,3'")),"GPS segments or poor accuracy handling");
  // Actual local CSV export must reach the native Storage Access Framework picker.
  js("[...$('body').querySelectorAll('button')].find(b=>b.textContent==='Export CSV').click()");
  for(int i=0;i<100&&field("output")==null;i++)Thread.sleep(100);
  check(field("output")!=null,"native guarded export did not open output picker");
  check(new String((byte[])field("output"),java.nio.charset.StandardCharsets.UTF_8).contains("latitude,longitude,segment,accuracy_m"),"CSV columns");
  getUiAutomation().executeShellCommand("input keyevent 4").close();
  for(int i=0;i<100&&field("output")!=null;i++)Thread.sleep(100);check(field("output")==null,"native picker did not clear");
  waitNative("active",true);waitJs("toolForeground===true");
  open("camera_scanner");waitJs("$('docVideo')?.srcObject?.active===true&&$('docCapture').disabled===false");js("window.scanStream=$('docVideo').srcObject;$('docCapture').click()");
  waitJs("!$('docResult').hidden&&!$('docSave').disabled&&scanStream.getTracks().every(t=>t.readyState==='ended')");
  open("tone_generator");js("window.acs=[];window.RealAudioContext=AudioContext;window.AudioContext=class extends RealAudioContext{constructor(...a){super(...a);acs.push(this)}};[...$('body').querySelectorAll('button')].find(b=>b.textContent==='Play').click()");
  waitJs("acs.length>0");js("[...$('body').querySelectorAll('button')].find(b=>b.textContent==='Stop').click()");waitJs("acs.every(a=>a.state==='closed')");
  open("countdown_timer");js("$('secs').value=7;$('secs').oninput();[...$('body').querySelectorAll('button')].find(b=>b.textContent==='Start').click()");
  waitJs("[...$('body').querySelectorAll('button')].some(b=>b.textContent==='Pause')");
  runOnMainSync(()->app.moveTaskToBack(true));waitNative("active",false);waitJs("toolForeground===false&&[...$('body').querySelectorAll('button')].some(b=>b.textContent==='Resume')");
  String before=js("$('answer').textContent");Thread.sleep(500);check(before.equals(js("$('answer').textContent")),"Countdown changed while backgrounded");
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);check(scheduler.getPendingJob(624042)!=null,"persisted update job lost");
  result.putString("stream","\nPASS quality Android WebView calculator, formulas, text, actual GPS registration/teardown and segmented track, native CSV export, retained scanner camera capture/release, audio resource closure, foreground countdown pause, and update scheduler\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable e){result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}}
}
