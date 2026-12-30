package za.co.tebza.toolbox;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.util.Base64;
import java.io.*;
import org.json.JSONObject;

/** On-demand local preview of one user-selected PDF page. */
final class PdfPreview {
 private final Main owner;
 private boolean busy;
 PdfPreview(Main owner){this.owner=owner;}
 void render(String id,String b64,long generation){
  if(id==null||!id.matches("[0-9]{1,12}")||!valid(generation))return;
  if(b64==null||b64.length()>28_000_000){result(id,generation,"","Page exceeds preview limit.");return;}
  synchronized(this){if(busy){result(id,generation,"","Renderer is finishing another request. Tap page to retry.");return;}busy=true;}
  new Thread(()->{
   File temp=null;Bitmap bitmap=null;String picture="",message="";
   try{
    if(!valid(generation))return;
    byte[] bytes=Base64.decode(b64,Base64.NO_WRAP);
    if(bytes.length>20_000_000||bytes.length<5)throw new IOException("Preview requires one PDF page under 20 MB.");
    temp=File.createTempFile("pdf-preview-",".tmp",owner.getCacheDir());
    try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);}
    if(!valid(generation))return;
    ParcelFileDescriptor fd=ParcelFileDescriptor.open(temp,ParcelFileDescriptor.MODE_READ_ONLY);
    PdfRenderer renderer;
    try{renderer=new PdfRenderer(fd);}catch(RuntimeException|IOException e){fd.close();throw e;}
    try(PdfRenderer r=renderer){
     if(r.getPageCount()!=1)throw new IOException("Preview expects one page.");
     try(PdfRenderer.Page page=r.openPage(0)){
      int w=page.getWidth(),h=page.getHeight();
      if(w<1||h<1)throw new IOException("Page dimensions unavailable");
      double scale=Math.min(1600d/Math.max(w,h),Math.sqrt(1400000d/((double)w*h)));
      bitmap=Bitmap.createBitmap(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),Bitmap.Config.ARGB_8888);
      bitmap.eraseColor(Color.WHITE);
      page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
      if(!valid(generation))return;
      ByteArrayOutputStream buf=new ByteArrayOutputStream();
      if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,buf)||buf.size()>6_000_000)throw new IOException("Preview could not be encoded.");
      picture="data:image/png;base64,"+Base64.encodeToString(buf.toByteArray(),Base64.NO_WRAP);
     }
    }
   }catch(Exception|OutOfMemoryError e){message="Preview unavailable. Try a smaller unencrypted PDF; export tools remain available.";}
   finally{if(bitmap!=null)bitmap.recycle();if(temp!=null)temp.delete();synchronized(this){busy=false;}}
   result(id,generation,picture,message);
  },"Toolbox-PDF-preview").start();
 }
 private boolean valid(long generation){return owner.active&&generation==owner.toolGeneration&&"pdf_editor".equals(owner.toolId);}
 private void result(String id,long generation,String picture,String message){
  owner.runOnUiThread(()->{if(valid(generation))owner.js("window.pdfPreviewResult?.("+JSONObject.quote(id)+","+JSONObject.quote(picture)+","+JSONObject.quote(message)+")");});
 }
 static void purge(Main owner){
  File[] files=owner.getCacheDir().listFiles((dir,name)->name.startsWith("pdf-preview-")&&name.endsWith(".tmp"));
  if(files!=null)for(File f:files)if(System.currentTimeMillis()-f.lastModified()>3600_000)f.delete();
 }
}
