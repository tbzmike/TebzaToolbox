package za.co.tebza.toolbox;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.webkit.WebView;
import java.lang.reflect.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public final class TransferInstrumentation extends Instrumentation {
 Activity app;WebView web;volatile Intent captured;final byte[] fixture="Tebza Toolbox transfer fixture".getBytes(java.nio.charset.StandardCharsets.UTF_8);
 static void check(boolean b,String reason){if(!b)throw new AssertionError(reason);}
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 String js(String s)throws Exception{
  CountDownLatch l=new CountDownLatch(1);String[] r={null};
  runOnMainSync(()->web.evaluateJavascript(s,v->{r[0]=v;l.countDown();}));
  check(l.await(8,TimeUnit.SECONDS),"WebView timeout");return r[0];
 }
 void waitJs(String exp)throws Exception{for(int i=0;i<150;i++){if("true".equals(js(exp)))return;Thread.sleep(100);}throw new AssertionError("Timed out: "+exp+" "+js("$('transferMessage')?.textContent"));}
 Object field(String n)throws Exception{Field f=app.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(app);}
 Uri create(Context c,String n,byte[] data)throws Exception{
  ContentValues values=new ContentValues();values.put(MediaStore.MediaColumns.DISPLAY_NAME,n);values.put(MediaStore.MediaColumns.MIME_TYPE,"application/octet-stream");
  values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/TebzaTransferTest");
  Uri uri=c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
  check(uri!=null,"Fixture MediaStore URI");
  try(OutputStream out=c.getContentResolver().openOutputStream(uri)){out.write(data);}
  return uri;
 }
 byte[] read(InputStream input)throws Exception{try(InputStream in=input;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))>=0)out.write(b,0,n);return out.toByteArray();}}
 @Override public void onStart(){
  Bundle result=new Bundle();Context c=getTargetContext();ArrayList<Uri> clean=new ArrayList<>();
  try{
   String stamp=Long.toString(System.currentTimeMillis());String fixtureName="toolbox-tests-"+stamp+".bin";
   Uri a=create(c,fixtureName,fixture),b=create(c,"toolbox-tests-"+stamp+"-empty.bin",new byte[0]),saved=create(c,"toolbox-tests-"+stamp+"-saved.bin",new byte[0]);Collections.addAll(clean,a,b,saved);
   Intent launch=new Intent(Intent.ACTION_VIEW,Uri.parse("tebzatools://open/file_transfer")).setClassName(c.getPackageName(),c.getPackageName()+".Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   app=startActivitySync(launch);web=(WebView)field("w");waitJs("current?.id==='file_transfer'&&$('transferPick')!==null");
   final Intent selection=new Intent();ClipData clip=ClipData.newRawUri("fixtures",a);clip.addItem(new ClipData.Item(b));clip.addItem(new ClipData.Item(a));selection.setClipData(clip);selection.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
   ActivityMonitor monitor=new ActivityMonitor(){@Override public ActivityResult onStartActivity(Intent i){
    if(Intent.ACTION_OPEN_DOCUMENT.equals(i.getAction())){captured=i;return new ActivityResult(Activity.RESULT_OK,selection);}return null;
   }};
   addMonitor(monitor);js("$('transferPick').click()");waitJs("JSON.parse(Native.transferStatus()).files.length===2&&!JSON.parse(Native.transferStatus()).busy");removeMonitor(monitor);
   check(captured!=null&&captured.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE,false)&&captured.hasCategory(Intent.CATEGORY_OPENABLE),"Native multiple SAF picker intent");
   check("true".equals(js("JSON.parse(Native.transferStatus()).files.some(f=>f.size===0)")),"Zero byte selection");
   captured=null;
   ActivityMonitor share=new ActivityMonitor(){@Override public ActivityResult onStartActivity(Intent i){
    if(Intent.ACTION_CHOOSER.equals(i.getAction())){captured=i;return new ActivityResult(Activity.RESULT_CANCELED,null);}return null;
   }};
   addMonitor(share);js("$('transferShare').click()");
   for(int i=0;i<50&&captured==null;i++)Thread.sleep(100);
   removeMonitor(share);check(captured!=null,"Opened native Android chooser");
   Intent target=captured.getParcelableExtra(Intent.EXTRA_INTENT);
   check(target!=null&&Intent.ACTION_SEND_MULTIPLE.equals(target.getAction()),"Multiple file ACTION_SEND_MULTIPLE");
   ArrayList<Uri> streams=target.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
   check(streams!=null&&streams.equals(Arrays.asList(a,b)),"Exact selected URIs");
   check(target.getClipData()!=null&&target.getClipData().getItemCount()==2,"ClipData all files");
   check((target.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0&&(target.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0,"Read-only URI permission");
   check("true".equals(js("JSON.parse(Native.transferStatus()).files.length===2")),"Chooser returns without dropping selected files");
   captured=null;
   ActivityMonitor save=new ActivityMonitor(){@Override public ActivityResult onStartActivity(Intent i){
    if(Intent.ACTION_CREATE_DOCUMENT.equals(i.getAction())){captured=i;return new ActivityResult(Activity.RESULT_OK,new Intent().setData(saved));}return null;
   }};
   addMonitor(save);js("Native.transferAction('save','0')");waitJs("JSON.parse(Native.transferStatus()).message.startsWith('Saved ')");removeMonitor(save);
   check(captured!=null&&fixtureName.equals(captured.getStringExtra(Intent.EXTRA_TITLE)),"Native save destination");
   check(Arrays.equals(fixture,read(c.getContentResolver().openInputStream(saved))),"Exact copied bytes");
   // Cancel a new file picker; queue remains intact.
   ActivityMonitor cancel=new ActivityMonitor(){@Override public ActivityResult onStartActivity(Intent i){if(Intent.ACTION_OPEN_DOCUMENT.equals(i.getAction()))return new ActivityResult(Activity.RESULT_CANCELED,null);return null;}};
   addMonitor(cancel);js("$('transferPick').click()");waitJs("JSON.parse(Native.transferStatus()).message==='Selection unchanged.'");removeMonitor(cancel);
   check("true".equals(js("JSON.parse(Native.transferStatus()).files.length===2")),"Cancel picker retained queue");
   // Single-file shares carry exactly one URI and the same read-only grant.
   js("Native.transferAction('remove','1')");waitJs("JSON.parse(Native.transferStatus()).files.length===1");
   captured=null;addMonitor(share);js("$('transferShare').click()");
   for(int i=0;i<50&&captured==null;i++)Thread.sleep(100);
   removeMonitor(share);check(captured!=null,"Single-file native chooser");
   Intent one=captured.getParcelableExtra(Intent.EXTRA_INTENT);
   check(one!=null&&Intent.ACTION_SEND.equals(one.getAction())&&a.equals(one.getParcelableExtra(Intent.EXTRA_STREAM))&&one.getClipData().getItemCount()==1&&"application/octet-stream".equals(one.getType()),"Single ACTION_SEND URI/type");
   // Verify exported input validation without invoking unauthorized providers.
   Object controller=field("transfer");Class<?> cls=controller.getClass();
   Method extract=cls.getDeclaredMethod("extract",Intent.class,boolean.class);extract.setAccessible(true);
   Intent malformed=new Intent(Intent.ACTION_SEND_MULTIPLE);ArrayList<Uri> wrong=new ArrayList<>();
   wrong.add(Uri.parse("file:///data/private.txt"));wrong.add(Uri.parse("https://example.invalid/file"));wrong.add(Uri.parse("content://com.android.externalstorage.documents/ungranted"));malformed.putParcelableArrayListExtra(Intent.EXTRA_STREAM,wrong);
   Collection<?> parsed=(Collection<?>)extract.invoke(null,malformed,true);check(parsed.size()==1&&parsed.iterator().next().equals(wrong.get(2)),"Only content URI scheme admitted");
   Method incoming=cls.getDeclaredMethod("incoming",Intent.class);incoming.setAccessible(true);
   runOnMainSync(()->{try{incoming.invoke(controller,malformed);}catch(Exception e){throw new RuntimeException(e);}});
   Field pending=cls.getDeclaredField("pending");pending.setAccessible(true);
   check(((Collection<?>)pending.get(controller)).isEmpty(),"No grant means incoming URI rejected before query");
   // Confirm native browsing path where the emulator has a suitable local network interface.
   js("$('transferBrowserTab').click();$('transferTrust').click();$('transferBrowser').click()");
   waitJs("!!JSON.parse(Native.transferStatus()).browserUrl||JSON.parse(Native.transferStatus()).message.includes('Connect to a trusted')||JSON.parse(Native.transferStatus()).message.includes('unavailable')");
   String link=new JSONArray("["+js("JSON.parse(Native.transferStatus()).browserUrl")+"]").getString(0);
   String lan="emulator has no suitable Wi-Fi/Ethernet interface; host socket test covers HTTP";
   if(!link.isEmpty()){
    java.net.URL url=new java.net.URL(link+"f/0");
    // Raw HTTP socket intentionally exercises the local browser server without
    // relaxing the Android app's cleartext networking policy.
    byte[] response;
    try(Socket socket=new Socket()){socket.connect(new InetSocketAddress(url.getHost(),url.getPort()),4000);socket.setSoTimeout(4000);socket.getOutputStream().write(("GET "+url.getPath()+" HTTP/1.0\r\nHost: "+url.getHost()+"\r\n\r\n").getBytes("US-ASCII"));socket.getOutputStream().flush();response=read(socket.getInputStream());}
    String responseText=new String(response,"ISO-8859-1");int headerEnd=responseText.indexOf("\r\n\r\n");
    check(headerEnd>=0&&responseText.startsWith("HTTP/1.0 200 OK")&&Arrays.equals(fixture,Arrays.copyOfRange(response,headerEnd+4,response.length)),"Native local browser bytes");
    runOnMainSync(()->app.moveTaskToBack(true));waitJs("!JSON.parse(Native.transferStatus()).browserUrl");
    boolean closed=false;try(Socket socket=new Socket()){socket.connect(new InetSocketAddress(url.getHost(),url.getPort()),2000);}catch(IOException expected){closed=true;}
    check(closed,"Native listener closed on background");lan="native local browser stream and foreground teardown passed";
   }
   result.putString("stream","\nPASS Android File Transfer: actual WebView entry + intercepted system multi-select and cancel, zero byte, deduped URI selection, single and multiple chooser target/action/type/read grants, malformed/ungranted input rejection, streamed save exact bytes; "+lan+". Quick Share/Bluetooth delivery remains physical-device testing.\n");
   finish(Activity.RESULT_OK,result);
  }catch(Throwable e){result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}
  finally{for(Uri u:clean)try{c.getContentResolver().delete(u,null,null);}catch(Exception ignored){}}
 }
}
