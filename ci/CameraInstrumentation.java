package za.co.tebza.toolbox;
import android.app.*;
import android.content.*;
import android.app.job.*;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.*;
import android.hardware.SensorManager;
import android.hardware.SensorEventListener;
import android.webkit.WebView;
import java.lang.reflect.Field;
import java.util.concurrent.*;
public final class CameraInstrumentation extends Instrumentation{
 Activity app;WebView web;
 @Override public void onCreate(Bundle arguments){super.onCreate(arguments);start();}
 static void check(boolean pass,String label){if(!pass)throw new AssertionError(label);}
 Object field(String name)throws Exception{Field f=app.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(app);}
 String js(String s)throws Exception{
  CountDownLatch l=new CountDownLatch(1);String[] result={null};
  runOnMainSync(()->web.evaluateJavascript(s,r->{result[0]=r;l.countDown();}));
  if(!l.await(8,TimeUnit.SECONDS))throw new AssertionError("WebView evaluation timed out "+s);return result[0];
 }
 void waitJs(String expr)throws Exception{for(int i=0;i<130;i++){if("true".equals(js(expr)))return;Thread.sleep(100);}throw new AssertionError("Timed out: "+expr+" status="+js("document.getElementById('answer')?.textContent")+" DETAIL="+js("document.getElementById('detail')?.textContent")+" HINT="+js("document.getElementById('docHint')?.textContent"));}
 void waitNative(String name,Object expected)throws Exception{for(int i=0;i<80;i++){if(expected.equals(field(name)))return;Thread.sleep(100);}throw new AssertionError(name+" expected "+expected+" actual "+field(name));}
 void shutter()throws Exception{
  waitJs("document.querySelector('#docVideo')?.srcObject?.active===true&&!$('docCapture').disabled");
  String bounds=js("(()=>{let r=$('docCapture').getBoundingClientRect();return [r.left,r.top,r.right,r.bottom,innerWidth,innerHeight,scrollY]})()");
  check("true".equals(js("(()=>{let r=$('docCapture').getBoundingClientRect();return r.left>=0&&r.top>=0&&r.right<=innerWidth+.5&&r.bottom<=innerHeight+.5&&scrollY===0})()")),"Capture shutter outside actual viewport "+bounds);
  System.out.println("PASS exact Android viewport shutter visibility, before any scroll or tap "+bounds);
 }
 @Override public void onStart(){Bundle result=new Bundle();try{
  Context c=getTargetContext();Intent launch=new Intent(Intent.ACTION_VIEW,Uri.parse("tebzatools://open/camera_scanner")).setClassName(c.getPackageName(),c.getPackageName()+".Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  app=startActivitySync(launch);web=(WebView)field("w");waitJs("current?.id==='camera_scanner'&&typeof DocumentScan==='object'&&typeof DocumentScan.detect==='function'");
  shutter();
  runOnMainSync(()->app.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
  waitJs("innerWidth>innerHeight");shutter();
  System.out.println("Capture diagnostics "+js("(()=>{let v=$('docVideo');return [v.videoWidth,v.videoHeight,v.readyState,typeof ImageCapture,typeof createImageBitmap,innerWidth,innerHeight]})()"));js("window.realScan=$('docVideo').srcObject;$('docCapture').click()");waitJs("!$('docResult').hidden&&realScan.getTracks().every(t=>t.readyState==='ended')");
  js("if(!$('docCorners').hidden)$('docReset').click()");
  waitJs("!$('docSave').hidden&&!$('docSave').disabled");
  check("true".equals(js("$('docImage').width>10&&$('docImage').height>10")),"real captured camera frame not retained");
  runOnMainSync(()->app.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
  waitJs("innerHeight>innerWidth");
  // Exercise local gallery import and batch output on actual packaged WebView.
  js("window.capturedExports=[];window.writeFile=(n,t,b)=>{b.arrayBuffer().then(buf=>capturedExports.push({n,t,buf}))};$('docAdd').click()");
  waitJs("$('docPages').textContent==='Pages (1)'");
  js("$('docStop').click();window.syntheticPhoto=(id,w,h)=>{let c=document.createElement('canvas');c.width=w;c.height=h;let g=c.getContext('2d');g.fillStyle='gray';g.fillRect(0,0,w,h);g.fillStyle='white';g.fillRect(10,10,w-20,h-20);c.toBlob(blob=>{let dt=new DataTransfer();dt.items.add(new File([blob],'fixture.png',{type:'image/png'}));$(id).files=dt.files;$(id).dispatchEvent(new Event('change'))},'image/png')};syntheticPhoto('docGalleryInput',400,600)");
  waitJs("!$('docResult').hidden&&!$('docReset').disabled");js("$('docReset').click()");waitJs("!$('docSave').disabled&&!$('docSave').hidden");js("$('docPdf').click()");
  waitJs("capturedExports.some(x=>x.n==='scan.pdf')");js("PDFLib.PDFDocument.load(capturedExports.find(x=>x.n==='scan.pdf').buf).then(d=>window.batchCount=d.getPageCount())");waitJs("window.batchCount===2");
  js("home();openTool('photo_editor');syntheticPhoto('image',600,400)");waitJs("$('photoPreview').width===600");
  js("[...$('body').querySelectorAll('button')].find(b=>b.textContent==='Rotate 90°').click();$('photoFormat').value='image/png';[...$('body').querySelectorAll('button')].find(b=>b.textContent==='Save image').click()");
  waitJs("capturedExports.some(x=>x.n==='edited.png')");js("window.photoBytes=new Uint8Array(capturedExports.find(x=>x.n==='edited.png').buf)");check("true".equals(js("photoBytes[0]===137&&photoBytes[1]===80&&$('photoPreview').width===400")),"PNG rotation output");
  js("home();openTool('gps_speedometer');positionUpdate(-25,28,3,36,null)");Thread.sleep(1000);js("positionUpdate(-25,28.001,3,36,null)");
  check("true".equals(js("live.distance>9&&live.distance<15")),"GPS speed integration");js("window.d=live.distance;positionUpdate(-25,28.01,70,36,null);positionUpdate(-25,28.02,3,36,null)");check("true".equals(js("live.distance===d")),"GPS bad fix rejection");
  System.out.println("PASS packaged WebView multipage gallery PDF, photo PNG rotation and GPS trip statistics");
  js("home();openTool('horizontal_length')");waitJs("current?.id==='horizontal_length'&&$('hlCamera').srcObject?.active===true");
  waitNative("mode",309);
  // The native sensor route is active; isolate deterministic angle fixtures from
  // the emulator's continuously reported fixed orientation only after this check.
  SensorManager manager=(SensorManager)field("sm");
  runOnMainSync(()->manager.unregisterListener((SensorEventListener)app));
  Thread.sleep(600);
  js("$('hlHeight').value='1.5';$('hlHeight').dispatchEvent(new Event('input'));window.angleTimer=setInterval(()=>horizontalSample(0,Math.sqrt(48),Math.sqrt(48)),80)");
  waitJs("$('hlDistance').textContent==='1.50 m'");js("clearInterval(angleTimer);window.angleTimer=setInterval(()=>horizontalSample(0,9.8,0),80)");
  waitJs("$('hlDistance').textContent==='—'&&$('hlStatus').textContent.includes('Aim farther down')");
  js("clearInterval(angleTimer);window.hlStream=$('hlCamera').srcObject;$('hlStop').click()");
  waitNative("mode",0);waitJs("hlStream.getTracks().every(t=>t.readyState==='ended')");
  js("$('hlStart').click()");waitJs("$('hlCamera').srcObject?.active===true");waitNative("mode",309);
  js("window.hlStream=$('hlCamera').srcObject");
  runOnMainSync(()->app.moveTaskToBack(true));waitNative("active",false);waitJs("hlStream.getTracks().every(t=>t.readyState==='ended')&&toolForeground===false");waitNative("mode",0);
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);check(scheduler.getPendingJob(624042)!=null,"update job lost");
  result.putString("stream","\nPASS scanner + horizontal Android runtime: actual camera grant/entry, visible portrait/landscape shutter without scrolling, camera frame capture and review, native gravity mode, calibrated math/horizon fixture, camera/sensor Stop/background teardown, retained update scheduler\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable e){result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}}
}
