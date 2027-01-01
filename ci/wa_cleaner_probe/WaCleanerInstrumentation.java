package za.co.tebza.toolbox;
import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Exercises the actual production engine on real user-granted synthetic SAF files. */
public final class WaCleanerInstrumentation extends Instrumentation {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    private boolean capture;
    @Override public void onCreate(Bundle args){super.onCreate(args);capture="true".equals(args.getString("capture"));start();}
    private void captureView(Activity a,String name)throws Exception{
        final android.graphics.Bitmap[] bitmap={null};
        runOnMainSync(()->{android.view.View v=a.getWindow().getDecorView();
            bitmap[0]=android.graphics.Bitmap.createBitmap(v.getWidth(),v.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
            v.draw(new android.graphics.Canvas(bitmap[0]));});
        File out=new File(a.getExternalFilesDir(null),name+".png");
        try(OutputStream f=new FileOutputStream(out)){check(bitmap[0].compress(android.graphics.Bitmap.CompressFormat.PNG,100,f),"actual view screenshot");}
        bitmap[0].recycle();
    }
    private WaMediaStore.Entry get(WaMediaStore.Scan s,String name){for(WaMediaStore.Entry e:s.files)if(e.name.equals(name))return e;throw new AssertionError("Missing "+name);}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            check(android.os.Build.FINGERPRINT.contains("generic")||android.os.Build.MODEL.contains("sdk_gphone")||android.os.Build.HARDWARE.contains("ranchu"),"Disposable emulator only");
            Context c=getTargetContext();WaMediaStore store=new WaMediaStore(c);
            if(capture){
                check(store.accounts().size()==2,"capture only synthetic granted fixture");
                Activity a=startActivitySync(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("tebzatools://open/whatsapp_storage_cleaner")).setClassName(c.getPackageName(),c.getPackageName()+".WhatsAppCleanerActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                Thread.sleep(2500);waitForIdleSync();captureView(a,"wa-dashboard");
                runOnMainSync(()->{android.view.View v=a.getWindow().getDecorView().findViewWithTag("Images");check(v!=null,"actual category view");v.performClick();});
                Thread.sleep(2500);waitForIdleSync();captureView(a,"wa-gallery");
                runOnMainSync(()->a.finish());result.putString("stream","PASS actual synthetic dashboard and gallery view capture; FLAG_SECURE unchanged\n");finish(Activity.RESULT_OK,result);return;
            }
            AtomicBoolean stop=new AtomicBoolean(false);
            WaMediaStore.Scan scan=store.scan(stop,s->{});check(store.accounts().size()==2,"two real SAF grants");
            WaMediaStore.Entry regular=get(scan,"sample.txt"),business=get(scan,"business.txt"),pin=get(scan,"business-duplicate.png");
            store.pin(pin,true);
            WaMediaStore.Report skipped=store.clean(Collections.singletonList(pin),stop,s->{});
            check(skipped.skipped==1&&skipped.success==0&&store.live(pin,false)!=null,"protected direct mutation guard");
            WaMediaStore.Report canceled=store.clean(Collections.singletonList(business),new AtomicBoolean(true),s->{});
            check(canceled.skipped==1&&canceled.success==0&&store.live(business,false)!=null,"cancellation before deletion");
            // Revoke write but retain persisted read permission on one real media root.
            c.getContentResolver().releasePersistableUriPermission(regular.account.tree,Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            check(store.granted(regular.account.tree,false)&&!store.granted(regular.account.tree,true),"read-only real SAF grant");
            WaMediaStore.Report partial=store.clean(Arrays.asList(regular,business),stop,s->{});
            check(partial.selected==2&&partial.success==1&&partial.failed==1&&partial.removed>0,"partial failure/writable peer: "+partial.text());
            check(store.live(regular,false)!=null,"read-only file not removed");
            List<WaMediaStore.Hold> holds=store.holds();check(holds.size()==1&&holds.get(0).e.name.equals("business.txt"),"exact single private backup");
            WaMediaStore.Report restored=store.restore(holds,stop,s->{});
            check(restored.success==1&&restored.failed==0&&store.holds().isEmpty(),"restored exact backup: "+restored.text());
            scan=store.scan(stop,s->{});business=get(scan,"business.txt");
            try(OutputStream out=c.getContentResolver().openOutputStream(business.uri(),"w")){out.write("Synthetic source changed after selection".getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            WaMediaStore.Report stale=store.clean(Collections.singletonList(business),stop,s->{});
            check(stale.success==0&&stale.failed==1&&store.holds().isEmpty(),"stale document not removed");
            List<WaMediaStore.Entry> empty=store.emptyFolders(store.scan(stop,s->{}).directories,stop,s->{});
            for(WaMediaStore.Entry e:empty)check(e.relative().contains("/")&&!e.account.tree.equals(regular.account.tree),"write-authorized nested empty folders only");
            check(!empty.isEmpty(),"empty nested folders discovered");
            WaMediaStore.Entry race=empty.get(0);
            android.net.Uri added=android.provider.DocumentsContract.createDocument(c.getContentResolver(),race.uri(),"text/plain","racing-new-file.txt");
            check(added!=null,"simulate new file created after empty scan");
            try(OutputStream out=c.getContentResolver().openOutputStream(added,"w")){out.write(new byte[]{1,2,3});}
            WaMediaStore.Report cleaned=store.cleanFolders(empty,stop);
            check(cleaned.skipped+cleaned.failed>=1,"formerly empty directory with a newly created file refused: "+cleaned.text());
            try(InputStream in=c.getContentResolver().openInputStream(added)){check(in!=null&&in.read()==1&&in.read()==2&&in.read()==3,"racing file preserved");}
            // Android may deny direct atomic rmdir despite granting SAF; failure is honest and nonrecursive.
            for(String detail:cleaned.details)if(detail.startsWith("Failed"))check(detail.contains("atomic")||detail.contains("Direct safe")||detail.contains("Permission denied")||detail.contains("rmdir")||detail.contains("Storage volume")||detail.contains("Document changed"),"unexpected empty-folder failure: "+detail);
            result.putString("stream","PASS actual SAF read-only denial, protected/cancel guards, partial writable peer cleanup, verified backup undo, stale metadata refusal and empty-folder scope\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){t.printStackTrace();result.putString("stream","FAIL: "+t+"\n");finish(Activity.RESULT_CANCELED,result);}
    }
}
