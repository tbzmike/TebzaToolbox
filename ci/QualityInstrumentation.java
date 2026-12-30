package za.co.tebza.toolbox;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.webkit.WebView;
import java.lang.reflect.Field;
import java.util.concurrent.*;
public final class QualityInstrumentation extends Instrumentation{
 Activity app;WebView web;
 @Override public void onCreate(Bundle a){super.onCreate(a);start();}
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 String js(String s)throws Exception{CountDownLatch l=new CountDownLatch(1);String[] r={null};runOnMainSync(()->web.evaluateJavascript(s,v->{r[0]=v;l.countDown();}));check(l.await(8,TimeUnit.SECONDS),"WebView evaluation timed out");return r[0];}
 void waitJs(String s)throws Exception{for(int i=0;i<180;i++){if("true".equals(js(s)))return;Thread.sleep(100);}throw new AssertionError("Timed out "+s+" result "+js("$('answer')?.textContent")+" preview "+js("$('pdfPreviewStatus')?.textContent"));}
 void launch(String id)throws Exception{Context c=getTargetContext();Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("tebzatools://open/"+id)).setClassName(c.getPackageName(),c.getPackageName()+".Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  app=startActivitySync(i);Field f=app.getClass().getDeclaredField("w");f.setAccessible(true);web=(WebView)f.get(app);waitJs("current?.id==='"+id+"'");
 }
 @Override public void onStart(){Bundle result=new Bundle();try{
  launch("pdf_editor");
  js("window.realExports=[];window.writeFile=(n,t,b)=>b.arrayBuffer().then(buf=>realExports.push({n,t,buf}));(async()=>{await loadLib('pdf-lib.min');let pdf=await PDFLib.PDFDocument.create(),p=pdf.addPage([300,400]),font=await pdf.embedFont(PDFLib.StandardFonts.Helvetica);p.drawText('Original selection',{x:35,y:300,size:12,font});p.setCropBox(20,30,260,340);p.setRotation(PDFLib.degrees(90));let bytes=await pdf.save(),dt=new DataTransfer();dt.items.add(new File([bytes],'native-preview.pdf',{type:'application/pdf'}));$('docs').files=dt.files;$('docs').dispatchEvent(new Event('change'));[...document.querySelectorAll('button')].find(b=>b.textContent==='Inspect pages').click()})()");
  waitJs("document.querySelectorAll('.pdf-page-row').length===1");
  js("document.querySelector('[aria-label=\"Preview page 1\"]').click()");
  waitJs("!$('pdfTools').hidden&&$('pdfCanvas').width>$('pdfCanvas').height&&$('pdfCanvas').width>50");
  check("true".equals(js("(()=>{let c=$('pdfCanvas'),g=c.getContext('2d'),data=g.getImageData(0,0,c.width,c.height).data;let n=0;for(let i=0;i<data.length;i+=4)if(data[i]<110&&data[i+1]<110&&data[i+2]<110)n++;return n>10})()")),"Native preview missing original dark text pixels");
  js("document.querySelector('[data-mark=text]').click();$('pdfText').value='Android test mark';let c=$('pdfCanvas'),r=c.getBoundingClientRect();c.onpointerdown({clientX:r.left+r.width*.2,clientY:r.top+r.height*.75,preventDefault(){}})");
  waitJs("document.querySelector('[aria-label=\"Preview page 1\"]').textContent.includes('1 marks')");
  js("$('pdfUndo').click();$('pdfRedo').click();[...document.querySelectorAll('button')].find(b=>b.textContent==='Export PDF').click()");
  waitJs("realExports.some(x=>x.n==='pages.pdf')");
  js("PDFLib.PDFDocument.load(realExports.find(x=>x.n==='pages.pdf').buf).then(d=>window.pagesOkay=d.getPageCount()===1&&d.getPage(0).getRotation().angle===90)");
  waitJs("window.pagesOkay===true");
  check(getTargetContext().getCacheDir().listFiles((d,n)->n.startsWith("pdf-preview-")).length==0,"Preview temporary file was left behind");
  System.out.println("PASS actual Android PdfRenderer with cropped rotated text page, visible pixels, text mark, undo/redo, preserved page rotation and cache cleanup");
  js("openTool('notes');$('dailyTitle').value='Saved Android note';$('dailyTitle').oninput();$('entry').value='persistent Android note';$('entry').oninput();$('dailyNew').click();$('entry').value='second draft';$('entry').oninput()");
  runOnMainSync(()->app.finish());Thread.sleep(600);launch("notes");
  waitJs("$('entry').value==='second draft'&&$('dailyList').options.length===2");
  js("$('dailyList').selectedIndex=0;$('dailyList').onchange()");waitJs("$('entry').value==='persistent Android note'");
  js("openTool('checklist');$('entry').value='First task';$('dailyAdd').click();document.querySelector('.dailyTask .task').click();$('dailyClearDone').click();$('dailyUndo').click()");
  waitJs("$('dailyTasks').querySelector('.task')?.textContent.includes('First task')&&$('answer').textContent==='0 remaining'");
  js("openTool('counter');$('dailyStep').value='5';$('dailyStep').onchange();$('dailyPlus').click();$('dailyPlus').click();$('dailyUndo').click()");waitJs("$('dailyCount').textContent==='5'");
  result.putString("stream","\nPASS Toolbox Android PDF preview and Daily persistent workspaces\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable e){result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}}
}
