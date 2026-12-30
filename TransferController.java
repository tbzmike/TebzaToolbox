package za.co.tebza.toolbox;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.*;
import android.os.*;
import android.provider.OpenableColumns;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

/** URI-only transfer queue. All user-selected grants stay temporary, not persisted. */
final class TransferController {
    static final int PICK = 51, SAVE = 52;
    private static final int MAX_FILES=100;
    private final Main activity;
    private final ArrayList<Entry> queue=new ArrayList<>();
    private final ArrayList<Uri> pending=new ArrayList<>();
    private volatile String snapshot="{}";
    private String status="Choose one or more files.";
    private boolean destroyed;
    private boolean picking, savingPicker, loading, incoming;
    private int generation;
    private SaveJob saveJob;
    private CancellationSignal queryCancel;
    private LocalTransfer local;
    private long sent;
    private int downloads;
    private long copied, copyingSize=-1;
    private Entry saveEntry;
    TransferController(Main activity){this.activity=activity;publish();}

    private final class Entry implements LocalTransfer.Source {
        final Uri uri; final String name,mime; final long size;
        Entry(Uri u,String n,String m,long z){uri=u;name=n;mime=m;size=z;}
        public String name(){return name;} public long size(){return size;}
        public InputStream open() throws IOException {
            InputStream in=activity.getContentResolver().openInputStream(uri);
            if(in==null) throw new IOException("File unavailable");
            return in;
        }
    }
    static String safeName(String raw) {
        if(raw==null) return "file";
        String name=raw.replaceAll("[\\x00-\\x1f\\x7f/\\\\\\u202a-\\u202e\\u2066-\\u2069]","_").trim();
        if(name.isEmpty()||name.equals(".")||name.equals("..")) name="file";
        return name.length()>180?name.substring(0,150)+"…"+name.substring(name.length()-29):name;
    }
    static String safeMime(String raw){
        return raw!=null&&raw.matches("[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+-]+")?raw:"application/octet-stream";
    }
    static boolean shareAction(Intent i){return i!=null&&(Intent.ACTION_SEND.equals(i.getAction())||Intent.ACTION_SEND_MULTIPLE.equals(i.getAction()));}
    static boolean isContent(Uri u){return u!=null&&"content".equalsIgnoreCase(u.getScheme())&&u.getAuthority()!=null&&!u.getAuthority().isEmpty()&&u.toString().length()<=4096;}
    static void addUri(Set<Uri> out,Uri u){if(out.size()<MAX_FILES&&isContent(u))out.add(u);}
    static List<Uri> extract(Intent data,boolean share) {
        LinkedHashSet<Uri> result=new LinkedHashSet<>();
        if(data==null)return new ArrayList<>();
        try {
            ClipData clip=data.getClipData();
            if(clip!=null)for(int i=0;i<clip.getItemCount()&&i<MAX_FILES;i++)addUri(result,clip.getItemAt(i).getUri());
            if(!share)addUri(result,data.getData());
            else if(Intent.ACTION_SEND_MULTIPLE.equals(data.getAction())){
                ArrayList<Parcelable> streams=data.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                if(streams!=null)for(Parcelable obj:streams){if(obj instanceof Uri)addUri(result,(Uri)obj);if(result.size()>=MAX_FILES)break;}
            } else {
                Parcelable obj=data.getParcelableExtra(Intent.EXTRA_STREAM);if(obj instanceof Uri)addUri(result,(Uri)obj);
            }
        } catch (RuntimeException ignored) {}
        return new ArrayList<>(result);
    }
    void incoming(Intent i){
        pending.clear();
        for(Uri uri:extract(i,true)){
            String authority=uri.getAuthority();
            if(authority.equals(activity.getPackageName())||authority.startsWith(activity.getPackageName()+"."))continue;
            try{
                android.content.pm.ProviderInfo provider=activity.getPackageManager().resolveContentProvider(authority,0);
                if(provider!=null&&activity.getPackageName().equals(provider.packageName))continue;
                if(activity.checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)==PackageManager.PERMISSION_GRANTED)pending.add(uri);
            }catch(RuntimeException ignored){}
        }
        incoming=true;
    }
    void enter(){
        close();
        if(incoming){incoming=false;ArrayList<Uri> u=new ArrayList<>(pending);pending.clear();if(u.isEmpty())status="No readable file was attached. Select files instead.";else {status="Review shared files before saving or forwarding.";load(u);}}
        publish();
    }
    void destroy(){destroyed=true;close();}
    void close(){
        generation++;
        if(queryCancel!=null)queryCancel.cancel();queryCancel=null;
        stopBrowser(false);cancelCopy(false);queue.clear();loading=picking=savingPicker=false;saveEntry=null;copied=0;copyingSize=-1;status="Choose one or more files.";publish();
    }
    void pause() {
        if(local!=null){stopBrowser(false);status="Local session stopped when you left the screen.";publish();}
    }
    void stop(){if(saveJob!=null)cancelCopy(true);}
    String state(){return snapshot;}
    private void publish(){
        try {
            JSONObject j=new JSONObject();JSONArray data=new JSONArray();long known=0;int unknown=0;
            for(Entry e:queue){JSONObject item=new JSONObject();item.put("name",e.name);item.put("type",e.mime);item.put("size",e.size);data.put(item);if(e.size<0)unknown++;else known=known>Long.MAX_VALUE-e.size?Long.MAX_VALUE:known+e.size;}
            j.put("files",data);j.put("knownBytes",known);j.put("unknown",unknown);j.put("message",status);
            j.put("busy",picking||loading||savingPicker||saveJob!=null);
            j.put("copying",saveJob!=null);j.put("copied",copied);j.put("copyingSize",copyingSize);
            j.put("browserUrl",local!=null&&local.isOpen()?local.url():"");j.put("sent",sent);j.put("downloads",downloads);
            snapshot=j.toString();
            if(!destroyed)activity.js("if(window.transferUpdate)window.transferUpdate(JSON.parse("+JSONObject.quote(snapshot)+"))");
        }catch(JSONException ignored){}
    }
    void action(String name,String arg){
        if(!"file_transfer".equals(activity.toolId)||!activity.active)return;
        if("stopBrowser".equals(name)){stopBrowser(true);return;}
        if("cancelCopy".equals(name)){cancelCopy(true);return;}
        if(picking||loading||savingPicker||saveJob!=null)return;
        switch(name){
            case "pick":pick();return;
            case "clear":stopBrowser(false);queue.clear();status="Selection cleared.";publish();return;
            case "share":share();return;
            case "browser":browser();return;
            case "remove":case "save":
                int n;try{n=Integer.parseInt(arg);}catch(Exception e){return;}
                if(n<0||n>=queue.size())return;
                if("remove".equals(name)){stopBrowser(false);queue.remove(n);status="File removed from the selection.";publish();}
                else save(queue.get(n));
                return;
        }
    }
    private void pick(){
        stopBrowser(false);
        if(queue.size()>=MAX_FILES){status="Select up to 100 files at a time.";publish();return;}
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        picking=true;publish();
        try{activity.startActivityForResult(i,PICK);}
        catch(ActivityNotFoundException|SecurityException e){picking=false;status="System file picker unavailable.";publish();}
    }
    boolean result(int code,int result,Intent data){
        if(code==PICK){
            if(!picking)return true;
            picking=false;if(!"file_transfer".equals(activity.toolId))return true;
            if(result!=Activity.RESULT_OK){status="Selection unchanged.";publish();return true;}
            load(extract(data,false));return true;
        }
        if(code==SAVE){
            if(!savingPicker)return true;
            savingPicker=false;Entry e=saveEntry;saveEntry=null;
            if(result==Activity.RESULT_OK&&data!=null&&isContent(data.getData())&&e!=null&&"file_transfer".equals(activity.toolId)){
                if(data.getData().equals(e.uri)){status="Choose a different destination to preserve the original.";publish();}
                else copy(e,data.getData());
            }else {status="Save cancelled.";publish();}
            return true;
        }
        return false;
    }
    private void load(List<Uri> uris){
        if(uris.isEmpty()){status="No readable files selected.";publish();return;}
        HashSet<Uri> seen=new HashSet<>();for(Entry e:queue)seen.add(e.uri);
        ArrayList<Uri> work=new ArrayList<>();for(Uri u:uris)if(seen.add(u)&&work.size()+queue.size()<MAX_FILES)work.add(u);
        if(work.isEmpty()){status="No new files selected (duplicates skipped).";publish();return;}
        final int token=generation;
        final CancellationSignal signal=new CancellationSignal();queryCancel=signal;loading=true;status="Checking selected files…";publish();
        new Thread(()->{
            ArrayList<Entry> found=new ArrayList<>();
            for(Uri u:work){
                if(signal.isCanceled())break;
                // Selection or receiving app must actually have been granted URI access.
                // Public providers may be readable without an explicit grant; still only
                // accept the user-selected content URI, never a filesystem path.
                try {
                    ContentResolver r=activity.getContentResolver();
                    String mime=safeMime(r.getType(u));String name=null;long size=-1;
                    try(Cursor c=r.query(u,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null,signal)){
                        if(c!=null&&c.moveToFirst()){
                            int ix=c.getColumnIndex(OpenableColumns.DISPLAY_NAME),sx=c.getColumnIndex(OpenableColumns.SIZE);
                            if(ix>=0&&!c.isNull(ix))name=c.getString(ix);
                            if(sx>=0&&!c.isNull(sx))size=Math.max(-1,c.getLong(sx));
                        }
                    }
                    // A missing metadata row is valid for some streaming providers,
                    // but don't probe their file data before the user chooses a method.
                    if(name==null)name="Shared file "+(found.size()+1);
                    found.add(new Entry(u,safeName(name),mime,size));
                }catch(RuntimeException ex){}
            }
            activity.runOnUiThread(()->{
                if(token!=generation||signal.isCanceled())return;
                queryCancel=null;loading=false;queue.addAll(found);
                status=found.size()+" file"+(found.size()==1?"":"s")+" added"+(found.size()<work.size()?". Some were unavailable.":". Choose a transfer method.");
                publish();
            });
        },"Toolbox-transfer-selection").start();
    }
    static String commonMime(List<String> types){
        if(types.isEmpty())return "*/*";String first=types.get(0),group=first.split("/")[0];boolean match=true,top=true;
        for(String m:types){match&=first.equals(m);top&=m.startsWith(group+"/");}
        return match?first:top?group+"/*":"*/*";
    }
    static Intent shareIntent(List<Uri> uris,List<String> types){
        if(uris.size()==0||uris.size()!=types.size())throw new IllegalArgumentException("Empty selection");
        String mime=commonMime(types);
        Intent i=new Intent(uris.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE).setType(mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ClipData clip=new ClipData("Selected files",new String[]{mime},new ClipData.Item(uris.get(0)));
        for(int n=1;n<uris.size();n++)clip.addItem(new ClipData.Item(uris.get(n)));
        i.setClipData(clip);
        if(uris.size()==1)i.putExtra(Intent.EXTRA_STREAM,uris.get(0));
        else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM,new ArrayList<>(uris));
        return i;
    }
    private void share(){
        if(queue.isEmpty()){status="Choose files first.";publish();return;}
        stopBrowser(false);
        ArrayList<Uri> uris=new ArrayList<>();ArrayList<String> types=new ArrayList<>();
        long pathChars=0;for(Entry e:queue){uris.add(e.uri);types.add(e.mime);pathChars+=e.uri.toString().length();}
        if(pathChars>60000){status="Selection is too complex for Android sharing. Send a smaller batch.";publish();return;}
        try{
            Intent i=shareIntent(uris,types);
            Intent chooser=Intent.createChooser(i,"Send with…");
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).setClipData(i.getClipData());
            chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,new ComponentName[]{new ComponentName(activity,Main.class)});
            status="Choose a method in Android. The selected app reports delivery, not Toolbox.";
            publish();activity.startActivity(chooser);
        }catch(ActivityNotFoundException|SecurityException e){status="No compatible share target or file grant. Select the files again.";publish();}
    }
    private void browser(){
        if(queue.isEmpty()){status="Choose files first.";publish();return;}
        stopBrowser(false);
        ConnectivityManager cm=activity.getSystemService(ConnectivityManager.class);
        LinkAddress link=null;
        if(cm!=null)for(Network network:cm.getAllNetworks()){
            NetworkCapabilities nc=cm.getNetworkCapabilities(network);
            if(nc==null||!(nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))||nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
            LinkProperties lp=cm.getLinkProperties(network);if(lp==null)continue;
            for(LinkAddress a:lp.getLinkAddresses()){
                if(a.getAddress() instanceof Inet4Address&&a.getAddress().isSiteLocalAddress()&&a.getPrefixLength()>0){link=a;break;}
            }
            if(link!=null)break;
        }
        if(link==null){status="Connect to a trusted local Wi-Fi or Ethernet network with a private IPv4 address.";publish();return;}
        int token=generation;
        try{
            final LocalTransfer[] instance=new LocalTransfer[1];
            LocalTransfer server=new LocalTransfer((Inet4Address)link.getAddress(),link.getPrefixLength(),new ArrayList<LocalTransfer.Source>(queue),(bytes,done,msg)->activity.runOnUiThread(()->{
                if(token==generation&&local==instance[0]){sent=bytes;downloads=done;status=msg;if(!local.isOpen()){local=null;activity.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}publish();}
            }));
            instance[0]=server;
            local=server;sent=0;downloads=0;status="Local session ready. Open the private link on the other device.";
            server.start();activity.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);publish();
        }catch(IOException|SecurityException e){status="Local connection unavailable on this network.";publish();}
    }
    private void stopBrowser(boolean announce){
        LocalTransfer session=local;local=null;if(session!=null){session.close();activity.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
        if(announce){status="Local link closed.";publish();}
    }
    private void save(Entry e){
        stopBrowser(false);savingPicker=true;saveEntry=e;publish();
        try{activity.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(e.mime).putExtra(Intent.EXTRA_TITLE,e.name),SAVE);}
        catch(ActivityNotFoundException|SecurityException ex){savingPicker=false;saveEntry=null;status="No save location picker available.";publish();}
    }
    private void copy(Entry e,Uri dest){
        SaveJob job=new SaveJob(e,dest,generation);saveJob=job;copied=0;copyingSize=e.size;status="Saving "+e.name+"…";publish();
        new Thread(job,"Toolbox-transfer-copy").start();
    }
    private void cancelCopy(boolean announce){
        SaveJob job=saveJob;saveJob=null;
        if(job!=null){job.cancelled=true;new Thread(job::closeStreams,"Toolbox-transfer-cancel").start();}
        if(announce){status="Save stopped. A partial destination file may remain.";publish();}
    }
    private final class SaveJob implements Runnable {
        final Entry source;final Uri dest;final int token;
        volatile boolean cancelled;volatile InputStream in;volatile OutputStream out;
        SaveJob(Entry s,Uri d,int t){source=s;dest=d;token=t;}
        void closeStreams(){InputStream i=in;OutputStream o=out;try{if(i!=null)i.close();}catch(IOException ignored){}try{if(o!=null)o.close();}catch(IOException ignored){}}
        public void run(){
            long total=0,last=0;boolean success=false;
            try(InputStream r=source.open()){
                in=r;if(cancelled)return;
                try(OutputStream w=activity.getContentResolver().openOutputStream(dest,"w")){
                    out=w;if(w==null)throw new IOException("No output");
                    byte[] bytes=new byte[64*1024];int n;
                    while(!cancelled&&(n=r.read(bytes))>=0){if(n==0)continue;w.write(bytes,0,n);total+=n;
                        long now=System.nanoTime();if(now-last>250000000L){final long count=total;last=now;activity.runOnUiThread(()->{if(saveJob==this&&generation==token){copied=count;publish();}});}}
                    if(!cancelled){w.flush();success=source.size<0||source.size==total;}
                }
            }catch(IOException|RuntimeException ignored){success=false;}
            finally{
                in=null;out=null;final boolean ok=success;final long count=total;
                activity.runOnUiThread(()->{if(saveJob==this&&generation==token){saveJob=null;copied=count;status=ok?"Saved "+source.name:"Unable to finish saving; a partial destination file may remain.";publish();}});
            }
        }
    }
}
