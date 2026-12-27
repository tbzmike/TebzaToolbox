package za.co.tebza.toolbox;
import android.app.*;
import android.os.*;
import android.content.*;
import android.media.*;
import android.media.projection.*;
import android.hardware.display.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.widget.Toast;
public class Capture extends Service{
 MediaProjection projection; MediaRecorder recorder; VirtualDisplay screen;boolean recording;
 android.net.Uri uri;ParcelFileDescriptor fd;
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int f,int id){
  if(recording)return START_NOT_STICKY;
  if(i==null||"stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
  NotificationManager n=getSystemService(NotificationManager.class);
  n.createNotificationChannel(new NotificationChannel("record","Screen capture",NotificationManager.IMPORTANCE_LOW));
  PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Capture.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
  startForeground(10,new Notification.Builder(this,"record").setSmallIcon(android.R.drawable.ic_menu_camera).setContentTitle("Recording screen").setContentText("Tap to stop and save").setContentIntent(stop).setOngoing(true).build());
  try{
   projection=getSystemService(MediaProjectionManager.class).getMediaProjection(-1,(Intent)i.getParcelableExtra("result"));
   projection.registerCallback(new MediaProjection.Callback(){public void onStop(){stopSelf();}},new Handler(getMainLooper()));
   DisplayMetrics m=new DisplayMetrics();getSystemService(WindowManager.class).getDefaultDisplay().getRealMetrics(m);
   double scale=Math.min(1,1600.0/Math.max(m.widthPixels,m.heightPixels));int w=(int)(m.widthPixels*scale/16)*16,h=(int)(m.heightPixels*scale/16)*16;
   ContentValues v=new ContentValues();v.put("_display_name","Toolbox-"+System.currentTimeMillis()+".mp4");v.put("mime_type","video/mp4");v.put("is_pending",1);
   uri=getContentResolver().insert(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,v);
   fd=getContentResolver().openFileDescriptor(uri,"rw");
   recorder=new MediaRecorder();recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
   recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);recorder.setVideoSize(w,h);recorder.setVideoEncodingBitRate(5000000);recorder.setVideoFrameRate(30);recorder.setOutputFile(fd.getFileDescriptor());recorder.prepare();
   screen=projection.createVirtualDisplay("Toolbox",w,h,m.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,recorder.getSurface(),null,null);recorder.start();recording=true;
  }catch(Exception e){stopSelf();}
  return START_NOT_STICKY;
 }
 public void onDestroy(){
  boolean ok=false;
  try{if(recording){recorder.stop();ok=true;}}catch(Exception e){}
  if(screen!=null)screen.release();if(recorder!=null)recorder.release();if(projection!=null)projection.stop();
  try{if(fd!=null)fd.close();if(uri!=null){if(ok){ContentValues v=new ContentValues();v.put("is_pending",0);getContentResolver().update(uri,v,null,null);}else getContentResolver().delete(uri,null,null);}}catch(Exception e){ok=false;}
  Toast.makeText(this,ok?"Saved in Movies":"Recording failed",Toast.LENGTH_LONG).show();super.onDestroy();
 }
}
