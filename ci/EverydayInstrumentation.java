package za.co.tebza.toolbox;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.webkit.WebView;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
public final class EverydayInstrumentation extends Instrumentation {
 Activity app;WebView web;
 @Override public void onCreate(Bundle a){super.onCreate(a);start();}
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 String js(String s)throws Exception{
  CountDownLatch l=new CountDownLatch(1);String[] r={null};
  runOnMainSync(()->web.evaluateJavascript(s,v->{r[0]=v;l.countDown();}));
  check(l.await(8,TimeUnit.SECONDS),"WebView timed out");return r[0];
 }
 void waitJs(String expr)throws Exception{
  for(int i=0;i<80;i++){if("true".equals(js(expr)))return;Thread.sleep(100);}
  throw new AssertionError("Timed out "+expr+" result "+js("document.getElementById('answer')?.textContent"));
 }
 void launch(String id)throws Exception {
  Context c=getTargetContext();Intent launch=new Intent(Intent.ACTION_VIEW,Uri.parse("tebzatools://open/"+id)).setClassName(c.getPackageName(),c.getPackageName()+".Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  app=startActivitySync(launch);Field f=app.getClass().getDeclaredField("w");f.setAccessible(true);web=(WebView)f.get(app);
  waitJs("current?.id==='"+id+"'&&typeof Everyday==='object'&&typeof everydayTool==='function'");
 }
 @Override public void onStart(){Bundle result=new Bundle();try{
  launch("monthly_budget");
  check("true".equals(js("(()=>{let total=0,modes=0;for(let id of Object.keys(Everyday.schema)){openTool(id);if(current.id!==id||document.querySelector('h1').textContent!==current.name)return false;total++;for(let key of Object.keys(Everyday.schema[id].modes)){let mode=$('ed-mode');if(mode){mode.value=key;mode.dispatchEvent(new Event('change'))};let demo=[...$('body').querySelectorAll('button')].find(b=>b.textContent==='Try an example');if(!demo)return false;demo.click();if(['Enter all values','Check values'].includes($('answer').textContent)||document.querySelectorAll('.ed-metric').length<2||document.documentElement.scrollWidth>innerWidth+1)return false;modes++}}return total===31&&modes===55})()")),"Native WebView 31 routes and 55 example modes with valid result cards");
  js("openTool('monthly_budget');[...$('body').querySelectorAll('button')].find(b=>b.textContent==='Try an example').click();$('ed-income').value='24000';$('body').oninput();document.querySelector('.ed-save').click()");
  waitJs("document.querySelector('.ed-history summary').textContent.includes('(1)')&&$('ed-income').value==='24000'");
  runOnMainSync(()->app.finish());Thread.sleep(550);
  launch("monthly_budget");
  waitJs("$('ed-income').value==='24000'&&document.querySelector('.ed-history summary').textContent.includes('(1)')");
  js("openTool('loan_payment');[...$('body').querySelectorAll('button')].find(b=>b.textContent==='Try an example').click()");
  waitJs("document.querySelectorAll('tbody tr').length>0&&$('answer').textContent!=='Check values'");
  result.putString("stream","\nPASS Everyday Android WebView: all 31 actual routes, 55 modes/results, fits viewport, saved draft/history survive activity recreation and loan amortization table.\n");
  finish(Activity.RESULT_OK,result);
 }catch(Throwable e){result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}}
}
