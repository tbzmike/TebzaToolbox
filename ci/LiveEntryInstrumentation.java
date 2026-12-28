package za.co.tebza.toolbox;
import android.app.*;
import android.content.*;
import android.app.job.*;
import android.net.Uri;
import android.os.*;
import android.webkit.WebView;
import java.lang.reflect.Field;
import java.util.concurrent.*;
public final class LiveEntryInstrumentation extends Instrumentation{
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
  for(int i=0;i<80;i++){if("true".equals(js(expr)))return;Thread.sleep(125);}
  throw new AssertionError("Timed out: "+expr+" status="+js("document.getElementById('answer')?.textContent"));
 }
 void open(String id)throws Exception{js("openTool('"+id+"')");waitJs("current?.id==='"+id+"'");}
 void home()throws Exception{js("home()");waitJs("testStreams.flatMap(s=>s.getTracks()).every(t=>t.readyState==='ended')");}
 void waitNative(String name,Object expected)throws Exception{for(int i=0;i<60;i++){if(expected.equals(field(name)))return;Thread.sleep(100);}throw new AssertionError(name+" expected "+expected+" got "+field(name));}
 @Override public void onStart(){Bundle result=new Bundle();try{
  Context c=getTargetContext();Intent launch=new Intent(Intent.ACTION_VIEW,Uri.parse("tebzatools://open/mirror")).setClassName(c.getPackageName(),c.getPackageName()+".Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  app=startActivitySync(launch);web=(WebView)field("w");waitJs("current?.id==='mirror'&&document.querySelector('video')?.srcObject?.active===true");
  js("window.testStreams=[document.querySelector('video').srcObject];window.testCalls=[];window.nativeGetMedia=navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);navigator.mediaDevices.getUserMedia=async spec=>{testCalls.push(spec);let s=await nativeGetMedia(spec);testStreams.push(s);return s}");
  home();System.out.println("PASS actual deep-link Mirror auto-start and leave released camera");
  String[] cameras={"magnifier","mirror","night_camera","colour_detector","qr_scanner","text_scanner","ascii_camera","camera_scanner","motion_capture","stop_motion","gps_camera"};
  for(String id:cameras){
   int count=Integer.parseInt(js("testCalls.length")),streams=Integer.parseInt(js("testStreams.length"));open(id);waitJs("testCalls.length>"+count);waitJs("testStreams.length>"+streams+"&&testStreams.at(-1)?.getVideoTracks().length>0");
   if(id.equals("gps_camera"))waitNative("gpsRegistered",true);
   home();waitNative("gpsRegistered",false);System.out.println("PASS live camera "+id);
  }
  for(String id:new String[]{"sound_meter","instrument_tuner","microphone"}){
   int count=Integer.parseInt(js("testCalls.length"));open(id);waitJs("testCalls.length>"+count+"&&testStreams.at(-1)?.getAudioTracks().some(t=>t.readyState==='live')");home();System.out.println("PASS live mic "+id);
  }
  for(String id:new String[]{"gps_speedometer","my_location","path_tracker"}){open(id);waitNative("gpsRegistered",true);home();waitNative("gpsRegistered",false);System.out.println("PASS native GPS "+id);}
  for(String id:new String[]{"compass","spirit_level","inclinometer","magnetic_field","light_meter","air_pressure","relative_altitude","rotation_speed","linear_acceleration","proximity_sensor","heart_rate","room_temperature","humidity","step_counter","g_force","vibration_meter","pendulum","metal_detector","protractor"}){
   open(id);int mode=Integer.parseInt(js("current.definition"));waitNative("mode",mode);js("document.getElementById('hold').click()");waitNative("mode",0);home();System.out.println("PASS native sensor selection/hold "+id);
  }
  for(String id:new String[]{"photo_editor","qr_generator","voice_recorder","speech_to_text","screen_recorder","ip_camera","walkie_talkie","wifi_call","device_control","ir_remote","file_transfer","tone_generator","metronome","flashlight"}){
   int count=Integer.parseInt(js("testCalls.length"));open(id);Thread.sleep(200);check(Integer.parseInt(js("testCalls.length"))==count,"unexpected automatic capture: "+id);home();
  }
  open("mirror");waitJs("document.querySelector('video')?.srcObject?.active===true");js("document.querySelector('#body button#cameraStart').hidden===true");
  runOnMainSync(()->app.moveTaskToBack(true));waitNative("active",false);waitJs("testStreams.flatMap(s=>s.getTracks()).every(t=>t.readyState==='ended')");
  System.out.println("PASS real Android task-background camera teardown");
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);check(scheduler.getPendingJob(624042)!=null,"update check job lost");
  result.putString("stream","\nPASS all live-tool entry, shortcut, sensor/GPS/audio, exclusions, background and update scheduler assertions\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable e){result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}}
}
