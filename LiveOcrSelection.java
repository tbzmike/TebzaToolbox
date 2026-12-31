package za.co.tebza.toolbox;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.Gravity;
import android.webkit.*;
import android.widget.FrameLayout;
import org.json.*;
import java.io.*;
import java.util.*;

/** One ephemeral explicitly requested English OCR geometry session. No network, disk or preview. */
final class LiveOcrSelection {
 private final Context context; private final FrameLayout host; private final Rect window; private Bitmap image;
 private final LiveSelectOverlay.TextReady callback; private final Handler main=new Handler(Looper.getMainLooper());
 private WebView web; private volatile byte[] png; private boolean closed;
 LiveOcrSelection(Context c,FrameLayout h,Rect bounds,Bitmap bitmap,LiveSelectOverlay.TextReady ready){
  context=c;host=h;window=new Rect(bounds);image=bitmap;callback=ready;
 }
 void start(){
  // Compress on an isolated worker. Ownership of the bitmap is transferred to it until completion.
  final Bitmap retained=image;image=null;
  main.postDelayed(()->finish(null,"Live OCR timed out. Try a smaller region."),45000);
  new Thread(()->{
   byte[] bytes=null;
   try{ByteArrayOutputStream out=new ByteArrayOutputStream();if(retained.compress(Bitmap.CompressFormat.PNG,100,out))bytes=out.toByteArray();}
   catch(Exception ignored){}
   final byte[] result=bytes;
   main.post(()->{
    if(closed){retained.recycle();return;}
    image=retained;if(result==null){finish(null,"Not enough memory for live OCR.");return;}
    open(result);
   });
  },"SmartSelect-optical").start();
 }
 private void open(byte[] bytes){
  try{
   png=bytes;web=new WebView(context);web.setBackgroundColor(Color.TRANSPARENT);web.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setAllowFileAccess(false);
   settings.setAllowContentAccess(false);settings.setDomStorageEnabled(false);
   web.setWebViewClient(new WebViewClient(){
    @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
    @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
     String path=r.getUrl().getPath();
     if(!"https".equals(r.getUrl().getScheme())||!"smart-select.invalid".equals(r.getUrl().getHost()))return empty();
     if("/selection.png".equals(path)){byte[] b=png;return b==null?empty():new WebResourceResponse("image/png",null,new ByteArrayInputStream(b));}
     if("/smart-select-live-ocr.html".equals(path)||path!=null&&path.matches("/vendor/(tesseract\\.min\\.js|worker\\.min\\.js|tesseract-core-lstm\\.wasm\\.js|eng\\.traineddata\\.gz)")){
      try{return new WebResourceResponse(path.endsWith(".html")?"text/html":path.endsWith(".js")?"application/javascript":"application/octet-stream","UTF-8",context.getAssets().open(path.substring(1)));}catch(Exception e){return empty();}
     }
     return empty();
    }
   });
   web.addJavascriptInterface(new Bridge(),"Result");
   host.addView(web,0,new FrameLayout.LayoutParams(1,1,Gravity.TOP|Gravity.LEFT));web.loadUrl("https://smart-select.invalid/smart-select-live-ocr.html");
  }catch(Exception e){finish(null,"Local OCR unavailable.");}
 }
 private static WebResourceResponse empty(){return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));}
 private final class Bridge {
  @JavascriptInterface public void failed(){main.post(()->finish(null,"Offline OCR failed. Draw a clearer region."));}
  @JavascriptInterface public void done(String geometry){
   main.post(()->{
    if(closed)return;
    try{finish(parse(geometry),null);}catch(Exception e){finish(null,"Exact OCR geometry unavailable. Use region OCR.");}
   });
  }
 }
 private LiveTextIndex parse(String json)throws Exception{
  if(image==null||json==null||json.length()>1_500_000)throw new IOException();
  JSONArray lines=new JSONArray(json);ArrayList<LiveTextIndex.Unit> all=new ArrayList<>();int run=0;
  for(int i=0;i<lines.length()&&all.size()<12000;i++){
   JSONArray words=lines.getJSONArray(i);ArrayList<LiveTextIndex.Unit> line=new ArrayList<>();run++;
   for(int w=0;w<words.length();w++){
    JSONArray word=words.getJSONArray(w);ArrayList<LiveTextIndex.Unit> glyphs=new ArrayList<>();
    for(int s=0;s<word.length();s++){
     JSONArray a=word.getJSONArray(s);String value=a.getString(0);
     if(value.isEmpty()||value.length()>12||value.trim().isEmpty())continue;
     RectF box=new RectF(a.getInt(1)+window.left,a.getInt(2)+window.top,a.getInt(3)+window.left,a.getInt(4)+window.top);
     if(box.isEmpty()||!new RectF(window).contains(box))continue;
     LiveTextIndex.Unit u=new LiveTextIndex.Unit(value,box,run,false);
     u.pixels=LiveTextIndex.fingerprint(image,box,window);if(u.pixels!=0)glyphs.add(u);
    }
    if(!LiveTextIndex.precise(glyphs))continue;
    if(!line.isEmpty())line.add(new LiveTextIndex.Unit(" ",new RectF(),run,false));line.addAll(glyphs);
   }
   if(LiveTextIndex.precise(line))all.addAll(line);
  }
  if(all.isEmpty())throw new IOException();return new LiveTextIndex(all,Collections.emptyList(),true);
 }
 private void finish(LiveTextIndex index,String error){if(closed)return;close();callback.ready(index,error);}
 void close(){
  if(closed)return;closed=true;main.removeCallbacksAndMessages(null);png=null;
  if(image!=null){image.recycle();image=null;}
  if(web!=null){try{web.stopLoading();web.removeJavascriptInterface("Result");host.removeView(web);web.destroy();}catch(RuntimeException ignored){}web=null;}
 }
}
