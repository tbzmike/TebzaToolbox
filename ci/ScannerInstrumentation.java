package za.co.tebza.toolbox;
import android.app.*;
import android.content.*;
import android.app.job.*;
import android.net.Uri;
import android.os.*;
import android.webkit.WebView;
import java.lang.reflect.Field;
import java.util.concurrent.*;
public final class ScannerInstrumentation extends Instrumentation{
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
  for(int i=0;i<100;i++){if("true".equals(js(expr)))return;Thread.sleep(125);}
  throw new AssertionError("Timed out: "+expr+" status="+js("document.getElementById('answer')?.textContent"));
 }
 @Override public void onStart(){Bundle result=new Bundle();try{
  Context c=getTargetContext();Intent launch=new Intent(Intent.ACTION_VIEW,Uri.parse("tebzatools://open/camera_scanner")).setClassName(c.getPackageName(),c.getPackageName()+".Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  app=startActivitySync(launch);web=(WebView)field("w");waitJs("current?.id==='camera_scanner'&&document.querySelector('#docVideo')?.srcObject?.active===true&&document.querySelector('#docCapture').disabled===false");
  js("window.realStream=$('docVideo').srcObject;window.realTrack=realStream.getVideoTracks()[0];$('docCapture').click()");
  waitJs("!$('docResult').hidden&& !$('docSave').disabled&&realTrack.readyState==='ended'");
  check("true".equals(js("$('docImage').width>10&&$('docImage').height>10")),"actual camera frame not retained");
  System.out.println("PASS actual authorized camera deep-link capture and hardware teardown");
  js("home();window.syntheticStreams=[];window.syntheticBlank=false;window.shift=0;navigator.mediaDevices.getUserMedia=async()=>{let x=document.createElement('canvas');x.width=800;x.height=640;let g=x.getContext('2d');let draw=()=>{g.fillStyle='#393c43';g.fillRect(0,0,800,640);if(!syntheticBlank){let dx=shift;g.beginPath();g.moveTo(120+dx,65);g.lineTo(640+dx,135);g.lineTo(695+dx,560);g.lineTo(98+dx,520);g.closePath();let gr=g.createLinearGradient(90,0,700,640);gr.addColorStop(0,'#b7b5ae');gr.addColorStop(1,'#f2f2e8');g.fillStyle=gr;g.fill();g.fillStyle='#141b20';for(let y=210;y<455;y+=28)g.fillRect(215+dx,y,330,7);g.fillStyle='#1d69dd';g.fillRect(330+dx,280,90,75)}};draw();let s=x.captureStream(12),i=setInterval(draw,80),t=s.getVideoTracks()[0],stop=t.stop.bind(t);t.stop=()=>{clearInterval(i);stop()};syntheticStreams.push(s);return s};openTool('camera_scanner')");
  waitJs("$('docVideo').srcObject?.active===true && $('docHint').textContent.includes('Page edges found')");
  js("window.edgeBefore=$('docOverlay').toDataURL();shift=35");
  waitJs("$('docOverlay').toDataURL()!==edgeBefore");
  check("true".equals(js("$('docResult').hidden")),"scanner auto captured without intent");
  js("$('docCapture').click()");
  waitJs("!$('docResult').hidden&&!$('docSave').disabled&&syntheticStreams.every(s=>!s.active)");
  check("true".equals(js("$('docImage').width>300&&$('docImage').width<750&&$('docImage').height<600")),"wrong corrected dimensions");
  check("true".equals(js("(()=>{let c=$('docImage'),d=c.getContext('2d').getImageData(0,0,c.width,c.height).data,n=0;for(let i=0;i<d.length;i+=4)if(d[i+2]-d[i]>75&&d[i+2]>d[i+1])n++;return n>200})()")),"blue graphic was lost");
  js("$('docAdjust').click()");
  waitJs("!$('docCorners').hidden");
  js("$('docApply').click()");
  waitJs("$('docCorners').hidden&&!$('docSave').disabled");
  js("syntheticBlank=true;$('docRetake').click()");waitJs("$('docHint').textContent.includes('Find the full page')&&$('docCapture').disabled===false");
  js("$('docCapture').click()");waitJs("!$('docResult').hidden&&!$('docSave').disabled");
  check("true".equals(js("$('answer').textContent==='No clear page detected'&&$('docImage').width>=798&&$('docImage').height>=638")),"no page fallback failed");
  js("$('docRetake').click()");waitJs("$('docVideo').srcObject?.active===true");
  runOnMainSync(()->app.moveTaskToBack(true));waitJs("syntheticStreams.every(s=>!s.active)");
  check("true".equals(js("toolForeground===false")),"not backgrounded");
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);check(scheduler.getPendingJob(624042)!=null,"update check job lost");
  result.putString("stream","\nPASS scanner Android WebView rendered changing synthetic document, capture, correction, RGB graphics, review, no-edge fallback and lifecycle; actual camera release and update job\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable e){result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}}
}
