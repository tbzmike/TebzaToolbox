package za.co.tebza.toolbox;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.hardware.display.*;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.*;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.nio.ByteBuffer;

/** OS-consented, visible foreground one-shot fallback. Never records video. */
public final class SmartSelectProjection extends Service {
 private final Handler main=new Handler(Looper.getMainLooper());
 private HandlerThread thread;
 private MediaProjection projection; private VirtualDisplay display; private ImageReader reader;
 private volatile boolean ended; private final java.util.concurrent.atomic.AtomicBoolean claimed=new java.util.concurrent.atomic.AtomicBoolean(); private long token;
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null||"cancel".equals(i.getAction())){end(null,"Screen sharing canceled.");return START_NOT_STICKY;}
  if(projection!=null)return START_NOT_STICKY;
  token=i.getLongExtra("token",-1);
  if(!SmartSelectActivity.isPending(token)){stopSelf();return START_NOT_STICKY;}
  NotificationManager manager=getSystemService(NotificationManager.class);
  manager.createNotificationChannel(new NotificationChannel("smart_select_capture","Smart Select capture",NotificationManager.IMPORTANCE_LOW));
  PendingIntent cancel=PendingIntent.getService(this,191,new Intent(this,SmartSelectProjection.class).setAction("cancel"),PendingIntent.FLAG_IMMUTABLE);
  startForeground(191,new Notification.Builder(this,"smart_select_capture").setContentTitle("Smart Select: one screenshot").setContentText("Tap to cancel. Screen sharing stops after one frame.").setContentIntent(cancel).setSmallIcon(android.R.drawable.ic_menu_crop).setOngoing(true).build());
  try {
   Intent grant=i.getParcelableExtra("grant");
   if(grant==null)throw new IllegalStateException("No consent received");
   projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,grant);
   if(projection==null)throw new IllegalStateException("Screen sharing unavailable");
   projection.registerCallback(new MediaProjection.Callback(){public void onStop(){end(null,"Android stopped screen sharing.");}},main);
   DisplayMetrics metrics=new DisplayMetrics();getSystemService(WindowManager.class).getDefaultDisplay().getRealMetrics(metrics);
   float scale=Math.min(1f,2400f/Math.max(metrics.widthPixels,metrics.heightPixels));
   int width=Math.max(1,Math.round(metrics.widthPixels*scale)),height=Math.max(1,Math.round(metrics.heightPixels*scale));
   thread=new HandlerThread("SmartSelect-one-frame");thread.start();
   Handler worker=new Handler(thread.getLooper());
   reader=ImageReader.newInstance(width,height,android.graphics.PixelFormat.RGBA_8888,2);
   final long started=SystemClock.uptimeMillis();
   reader.setOnImageAvailableListener(r->{
    Bitmap result=null;
    try(Image image=r.acquireLatestImage()){
     if(ended||image==null||SystemClock.uptimeMillis()-started<280||!claimed.compareAndSet(false,true))return; // discard transition frame
     Image.Plane plane=image.getPlanes()[0];
     int stride=plane.getRowStride(),pixel=plane.getPixelStride();
     if(pixel!=4||stride%4!=0||stride/4<width)throw new IllegalStateException("Unexpected screen format");
     ByteBuffer buffer=plane.getBuffer();
     // Row padding is not part of the selected image.
     Bitmap padded=Bitmap.createBitmap(stride/4,height,Bitmap.Config.ARGB_8888);
     try{
      if(buffer.remaining()<padded.getByteCount()){
       ByteBuffer copy=ByteBuffer.allocate(padded.getByteCount());copy.put(buffer);copy.rewind();padded.copyPixelsFromBuffer(copy);
      }else padded.copyPixelsFromBuffer(buffer);
      result=Bitmap.createBitmap(padded,0,0,width,height);
      if(result==padded)result=padded.copy(Bitmap.Config.ARGB_8888,false);
     }finally{padded.recycle();}
     if(result==null||SmartSelectService.blank(result)){if(result!=null)result.recycle();result=null;main.post(()->end(null,"Blank or protected screen. Capture stopped."));return;}
     Bitmap captured=result;result=null;
     main.post(()->end(captured,null));
    }catch(Exception e){main.post(()->end(null,"Could not capture the screen."));}
    finally{if(result!=null)result.recycle();}
   },worker);
   display=projection.createVirtualDisplay("Toolbox Smart Select",width,height,metrics.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,worker);
   main.postDelayed(()->end(null,"Screen sharing timed out."),5000);
  }catch(Exception e){end(null,"Android screen sharing unavailable or denied.");}
  return START_NOT_STICKY;
 }
 private void end(Bitmap bitmap,String problem){
  if(ended){if(bitmap!=null)bitmap.recycle();return;}
  ended=true;main.removeCallbacksAndMessages(null);
  // Always stop the capture before presenting the crop.
  release();
  SmartSelectActivity.projectionResult(token,bitmap,problem);
  stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
 }
 private void release(){
  if(display!=null){display.release();display=null;}
  if(reader!=null){reader.setOnImageAvailableListener(null,null);reader.close();reader=null;}
  if(projection!=null){MediaProjection p=projection;projection=null;try{p.stop();}catch(Exception ignored){}}
  if(thread!=null){thread.quitSafely();thread=null;}
 }
 @Override public void onDestroy(){if(!ended){ended=true;release();SmartSelectActivity.projectionResult(token,null,"Screen sharing stopped.");}super.onDestroy();}
}
