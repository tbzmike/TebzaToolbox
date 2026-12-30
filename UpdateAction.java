package za.co.tebza.toolbox;
import android.content.*;
/** Explicit internal notification actions; nothing exported to other apps. */
public final class UpdateAction extends BroadcastReceiver{
 @Override public void onReceive(Context c,Intent i){
  String action=i.getAction();if("pause".equals(action))UpdateDownload.pause(c,false);else if("stop".equals(action))UpdateDownload.pause(c,true);else if("resume".equals(action)){ReleaseMetadata.Asset a=UpdateDownload.current(c);UpdateDownload.request(c,a,UpdateDownload.p(c).getBoolean("download_metered",false),true);}
 }
}
