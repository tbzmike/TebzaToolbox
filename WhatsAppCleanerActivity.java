package za.co.tebza.toolbox;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.io.*;

/** Dedicated local native media-cleaning workbench. All operations are explicit. */
public final class WhatsAppCleanerActivity extends Activity {
    static final String ID="whatsapp_storage_cleaner";
    static final int ACCOUNT=610,SAFETY=611,REPORT=612;
    private WaMediaStore store;
    private final ExecutorService work=Executors.newSingleThreadExecutor(r->new Thread(r,"WhatsApp-cleaner-worker"));
    private final ThreadPoolExecutor images=new ThreadPoolExecutor(2,2,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32),r->new Thread(r,"WhatsApp-cleaner-image"),new ThreadPoolExecutor.DiscardPolicy());
    private final ScheduledExecutorService filterWorker=Executors.newSingleThreadScheduledExecutor(r->new Thread(r,"WhatsApp-cleaner-filter"));
    private final android.util.LruCache<String,Bitmap> thumbs=new android.util.LruCache<String,Bitmap>(5*1024*1024){protected int sizeOf(String k,Bitmap v){return v.getByteCount();}};
    private final Handler main=new Handler(Looper.getMainLooper());
    private final LinkedHashSet<String> selection=new LinkedHashSet<>();
    private final ArrayList<WaMediaStore.Entry> visible=new ArrayList<>();
    private final Map<String,WaMediaStore.Entry> visibleByKey=new HashMap<>();
    private List<WaMediaStore.Entry> all=Collections.emptyList(),dirs=Collections.emptyList();
    private Set<String> pins=Collections.emptySet();
    private int bg,surface,text,sub,accent,onAccent;
    private boolean busy,closing,dragMode;
    private long revision,lastProgress;
    private volatile long filterRevision;
    private ScheduledFuture<?> pendingFilter;
    private AtomicBoolean stop;
    private LinearLayout root,controls;
    private TextView scanCount,status,selectedLabel,actions,dragButton,cancelButton,accountLabel,empty;
    private EditText search;
    private GridView grid;
    private MediaTiles tiles;
    private String accountFilter="",typeFilter="All media";
    private WaMediaStore.Report lastReport;
    private String pendingAction="";
    private Uri pendingSafetyGrant;
    private List<WaMediaStore.Entry> pendingItems=Collections.emptyList();
    private WaMediaPreview preview;
    private final Set<Integer> dragVisited=new HashSet<>();
    private boolean dragSelect;
    private float dragX,dragY;
    static boolean isRoute(Intent i){if(i==null)return false;Uri d=i.getData();return d!=null&&"tebzatools".equals(d.getScheme())&&"open".equals(d.getHost())&&("/"+ID).equals(d.getPath());}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        store=new WaMediaStore(this);images.allowCoreThreadTimeOut(true);pins=store.pins();
        boolean dark=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        bg=dark?0xff101914:0xffedf5f0;surface=dark?0xff1e3127:0xffffffff;text=dark?0xfff0fff5:0xff142a1e;sub=dark?0xffaacbbb:0xff4a6356;accent=dark?0xff79e1a7:0xff096a3d;onAccent=dark?0xff123724:0xffffffff;
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        if(!dark)getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        createView();UpdateWatch.channel(this);UpdateWatch.ensureScheduled(this);
        // Never scan, inspect or remove anything merely because an external shortcut opened.
    }
    int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView label(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    GradientDrawable shape(int color,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    TextView button(String s,boolean primary,Runnable run){
        TextView t=label(s,13,primary?onAccent:text,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(8),dp(10),dp(8),dp(10));t.setMinHeight(dp(43));
        t.setBackground(shape(primary?accent:surface,primary?0:sub,12));t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->{if(!busy)run.run();else toast("Finish or cancel the current operation first");});return t;
    }
    void weight(LinearLayout row,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);p.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(v,p);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void message(String title,String s){if(!closing)new AlertDialog.Builder(this).setTitle(title).setMessage(s).setPositiveButton("OK",null).show();}
    private void createView(){
        root=column();root.setBackgroundColor(bg);root.setPadding(dp(10),dp(8),dp(10),dp(8));
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(10)+i.getSystemWindowInsetLeft(),dp(8)+i.getSystemWindowInsetTop(),dp(10)+i.getSystemWindowInsetRight(),dp(8)+i.getSystemWindowInsetBottom());return i.consumeSystemWindowInsets();
        });
        LinearLayout bar=row();TextView back=button("‹ Toolbox",false,this::finish);bar.addView(back,new LinearLayout.LayoutParams(dp(88),-2));
        TextView title=label("WhatsApp storage cleaner",20,text,true);title.setPadding(dp(10),0,0,0);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar);
        TextView privacy=label("Local media only · preview, protect and back up before removal",12,sub,false);privacy.setPadding(dp(4),dp(4),0,dp(5));root.addView(privacy);
        LinearLayout sources=row();weight(sources,button("Add account",false,this::addAccount));weight(sources,button("Accounts",false,this::accounts));weight(sources,button("Scan media",true,this::scan));root.addView(sources);
        accountLabel=label("",12,sub,false);accountLabel.setPadding(dp(4),dp(4),0,dp(3));accountLabel.setSingleLine(true);accountLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);root.addView(accountLabel);
        LinearLayout filters=row();weight(filters,button("Account ▾",false,this::filterAccounts));weight(filters,button("Type ▾",false,this::filterTypes));weight(filters,button("Smart picks ▾",false,this::smart));root.addView(filters);
        search=new EditText(this);search.setTextColor(text);search.setHintTextColor(sub);search.setTextSize(14);search.setSingleLine(true);search.setHint("Search filename or media folder");search.setContentDescription("Search WhatsApp media");search.setPadding(dp(12),dp(6),dp(12),dp(6));search.setBackground(shape(surface,sub,12));root.addView(search,new LinearLayout.LayoutParams(-1,dp(44)));
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){if(!busy){selection.clear();filter();}}public void afterTextChanged(Editable e){}});
        LinearLayout selectBar=row();dragButton=button("Drag select: off",false,()->{dragMode=!dragMode;dragButton.setText("Drag select: "+(dragMode?"on":"off"));toast(dragMode?"Drag across tiles to tick or untick. Turn off to scroll.":"Normal scrolling restored");});
        weight(selectBar,button("Select visible",false,()->{for(WaMediaStore.Entry e:visible)if(!pins.contains(e.key())&&selection.size()<WaMediaStore.MAX_MUTATION)selection.add(e.key());refreshSelection();}));
        weight(selectBar,dragButton);weight(selectBar,button("Clear selection",false,()->{selection.clear();refreshSelection();}));root.addView(selectBar);
        scanCount=label("No scan yet. Add an account, then scan.",12,sub,false);scanCount.setPadding(dp(4),dp(3),0,dp(2));root.addView(scanCount);
        FrameLayout content=new FrameLayout(this);
        grid=new GridView(this){@Override public boolean dispatchTouchEvent(MotionEvent event){if(dragMode&&!busy)return dragTouch(event);return super.dispatchTouchEvent(event);}};grid.setNumColumns(getResources().getConfiguration().screenWidthDp>=600?3:2);grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setVerticalSpacing(dp(6));grid.setHorizontalSpacing(dp(6));grid.setClipToPadding(false);grid.setPadding(0,dp(4),0,dp(4));tiles=new MediaTiles();grid.setAdapter(tiles);
        content.addView(grid,new FrameLayout.LayoutParams(-1,-1));empty=label("Choose an exact WhatsApp Media folder first. Nothing is deleted automatically.",16,sub,false);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(20),dp(20),dp(20),dp(20));content.addView(empty,new FrameLayout.LayoutParams(-1,-1));grid.setEmptyView(empty);
        root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        selectedLabel=label("0 selected",15,text,true);selectedLabel.setPadding(dp(6),dp(4),0,dp(4));root.addView(selectedLabel);
        LinearLayout bottom=row();actions=button("Review selected",true,this::review);weight(bottom,actions);weight(bottom,button("Protected",false,this::protectedList));weight(bottom,button("Trash / report",false,this::trashMenu));root.addView(bottom);
        status=label("No media access has been requested.",12,sub,false);status.setPadding(dp(4),dp(3),0,0);root.addView(status);
        cancelButton=button("Cancel operation",false,()->{});cancelButton.setOnClickListener(v->{if(stop!=null){stop.set(true);status.setText("Canceling safely…");}});cancelButton.setVisibility(View.GONE);root.addView(cancelButton);
        setContentView(root);root.requestApplyInsets();refreshAccountLabel();
    }
    private void refreshAccountLabel(){List<WaMediaStore.Account> a=store.accounts();accountLabel.setText(a.size()+" granted media folder"+(a.size()==1?"":"s")+(accountFilter.isEmpty()?" · All accounts":" · Selected account"));if(a.isEmpty())status.setText("Android folder permission required. Use Add account.");}
    private void addAccount(){
        new AlertDialog.Builder(this).setTitle("Grant the exact WhatsApp Media folder").setItems(new String[]{"WhatsApp · Android/media/com.whatsapp/WhatsApp/Media","WhatsApp Business · Android/media/com.whatsapp.w4b/WhatsApp Business/Media","Second / legacy WhatsApp Media folder","Open WhatsApp storage help"},(d,n)->{
            if(n==3){storageHelp();return;}Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            if(n<2){String path=n==0?"primary:Android/media/com.whatsapp/WhatsApp/Media":"primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media";i.putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUri(WaMediaPolicy.AUTHORITY,path));}
            try{startActivityForResult(i,ACCOUNT);}catch(RuntimeException e){message("Folder access","Android folder picker unavailable. Use WhatsApp's own Manage storage screen.");}
        }).setNegativeButton("Cancel",null).show();
    }
    private void accounts(){
        List<WaMediaStore.Account> list=store.accounts();if(list.isEmpty()){addAccount();return;}
        String[] items=new String[list.size()+1];for(int i=0;i<list.size();i++){WaMediaStore.Account a=list.get(i);items[i]=a.title()+"\n"+(store.granted(a.tree,true)?"Read & write":store.granted(a.tree,false)?"Read-only":"Permission missing");}items[list.size()]="Add another account";
        new AlertDialog.Builder(this).setTitle("Media folders").setItems(items,(d,n)->{
            if(n==list.size()){addAccount();return;}WaMediaStore.Account a=list.get(n);
            new AlertDialog.Builder(this).setTitle(a.label).setMessage(a.root+"\nRemoving the folder permission never deletes media. Trash restoration requires granting that original folder again.")
            .setPositiveButton("Remove access",(x,y)->{store.forget(a);selection.clear();all=Collections.emptyList();dirs=Collections.emptyList();accountFilter="";filter();refreshAccountLabel();scanCount.setText("Access removed. Scan remaining folders.");}).setNeutralButton("Grant again",(x,y)->addAccount()).setNegativeButton("Cancel",null).show();
        }).setNegativeButton("Close",null).show();
    }
    private void storageHelp(){
        new AlertDialog.Builder(this).setTitle("WhatsApp → Settings → Storage and data → Manage storage").setItems(new String[]{"Open WhatsApp","Open WhatsApp Business","Android app settings"},(d,n)->{
            String pkg=n==1?"com.whatsapp.w4b":"com.whatsapp";try{
                Intent launch=n<2?getPackageManager().getLaunchIntentForPackage(pkg):null;
                if(launch!=null)startActivity(launch);else startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+pkg)));
            }catch(RuntimeException e){message("Open manually","Open WhatsApp → Settings → Storage and data → Manage storage.");}
        }).setNegativeButton("Close",null).show();
    }
    private void filterAccounts(){
        final List<WaMediaStore.Account> a=store.accounts();String[] rows=new String[a.size()+1];rows[0]="All accounts";for(int i=0;i<a.size();i++)rows[i+1]=a.get(i).title();
        new AlertDialog.Builder(this).setTitle("Show account").setItems(rows,(d,n)->{accountFilter=n==0?"":a.get(n-1).tree.toString();selection.clear();filter();refreshAccountLabel();}).setNegativeButton("Cancel",null).show();
    }
    private void filterTypes(){String[] types={"All media","Photos","Videos","Voice notes & audio","Documents & other","Protected only"};
        new AlertDialog.Builder(this).setTitle("Media type").setItems(types,(d,n)->{typeFilter=types[n];selection.clear();filter();}).setNegativeButton("Cancel",null).show();}
    static boolean image(WaMediaStore.Entry e){return e.mime.startsWith("image/");}
    static boolean video(WaMediaStore.Entry e){return e.mime.startsWith("video/");}
    static boolean audio(WaMediaStore.Entry e){String n=e.name.toLowerCase(Locale.ROOT);return e.mime.startsWith("audio/")||n.endsWith(".opus")||n.endsWith(".ogg")||n.endsWith(".m4a")||n.endsWith(".aac");}
    private boolean type(WaMediaStore.Entry e,String f,Set<String> protectedSet){switch(f){case "Photos":return image(e);case "Videos":return video(e);case "Voice notes & audio":return audio(e);case "Documents & other":return !image(e)&&!video(e)&&!audio(e);case "Protected only":return protectedSet.contains(e.key());default:return true;}}
    private void filter(){
        visible.clear();visibleByKey.clear();tiles.notifyDataSetChanged();refreshSelection();
        final long token=++filterRevision;final List<WaMediaStore.Entry> data=all;final String account=accountFilter,kind=typeFilter,q=search.getText().toString().trim().toLowerCase(Locale.ROOT);final Set<String> protectedSet=new HashSet<>(pins);
        if(pendingFilter!=null)pendingFilter.cancel(true);
        pendingFilter=filterWorker.schedule(()->{
            ArrayList<WaMediaStore.Entry> filtered=new ArrayList<>();
            for(WaMediaStore.Entry e:data){if(Thread.currentThread().isInterrupted()||token!=filterRevision)return;if((account.isEmpty()||account.equals(e.account.tree.toString()))&&type(e,kind,protectedSet)&&
                    (q.isEmpty()||e.name.toLowerCase(Locale.ROOT).contains(q)||e.relative().toLowerCase(Locale.ROOT).contains(q)))filtered.add(e);}
            filtered.sort((a,b)->{int by=Long.compare(b.modified,a.modified);return by!=0?by:a.name.compareToIgnoreCase(b.name);});
            main.post(()->{if(closing||token!=filterRevision)return;visible.clear();visible.addAll(filtered);visibleByKey.clear();for(WaMediaStore.Entry e:filtered)visibleByKey.put(e.key(),e);tiles.notifyDataSetChanged();empty.setText(all.isEmpty()?"No scanned media. Add account or scan again.":"No files match this filter.");scanCount.setText(visible.size()+" visible · "+all.size()+" scanned · "+kind);refreshSelection();});
        },120,TimeUnit.MILLISECONDS);
    }
    private interface Job<T>{T run(AtomicBoolean c,WaMediaStore.Progress p)throws Exception;}
    private interface Done<T>{void done(T r);}
    private <T> void run(String caption,Job<T> job,Done<T> done){
        if(busy||closing)return;busy=true;lastProgress=0;stop=new AtomicBoolean(false);final AtomicBoolean token=stop;long generation=++revision;
        status.setText(caption);cancelButton.setVisibility(View.VISIBLE);grid.setEnabled(false);search.setEnabled(false);
        work.execute(()->{
            try{
                T result=job.run(token,s->{long now=SystemClock.elapsedRealtime();if(now-lastProgress<200)return;lastProgress=now;main.post(()->{if(!closing&&generation==revision&&!token.get())status.setText(s);});});
                main.post(()->{if(!closing&&generation==revision){finishWork();done.done(result);}});
            }catch(Exception e){main.post(()->{if(!closing&&generation==revision){finishWork();status.setText(WaMediaStore.error(e));}});}
        });
    }
    private void finishWork(){busy=false;stop=null;cancelButton.setVisibility(View.GONE);grid.setEnabled(true);search.setEnabled(true);}
    private void scan(){
        selection.clear();all=Collections.emptyList();dirs=Collections.emptyList();filter();run("Scanning granted folders…",store::scan,r->{
            all=Collections.unmodifiableList(r.files);dirs=Collections.unmodifiableList(r.directories);pins=store.pins();filter();status.setText(r.partial?"Scan partial · "+r.notes.size()+" folder/access issues; tap Accounts to review":"Scan complete. Select items to review.");
            if(r.partial&&!r.notes.isEmpty()){StringBuilder s=new StringBuilder("Only authorized readable media was listed. Some folders could not be read.\n");for(int i=0;i<Math.min(20,r.notes.size());i++)s.append("\n").append(r.notes.get(i));message("Scan limitations",s.toString());}
        });
    }
    private void toggle(WaMediaStore.Entry e){if(busy)return;if(pins.contains(e.key())){toast("Protected item — remove protection explicitly first");return;}if(!selection.remove(e.key())&&selection.size()<WaMediaStore.MAX_MUTATION)selection.add(e.key());refreshSelection();}
    private boolean dragTouch(MotionEvent event){
        if(!dragMode||busy)return false;
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:dragVisited.clear();int p=grid.pointToPosition((int)event.getX(),(int)event.getY());dragSelect=p<0||p>=visible.size()||!selection.contains(visible.get(p).key());dragX=event.getX();dragY=event.getY();dragAt(dragX,dragY);return true;
            case MotionEvent.ACTION_MOVE:for(int h=0;h<event.getHistorySize();h++)dragLine(event.getHistoricalX(h),event.getHistoricalY(h));dragLine(event.getX(),event.getY());return true;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:dragVisited.clear();return true;
            default:return true;
        }
    }
    private void dragLine(float x,float y){float dx=x-dragX,dy=y-dragY;int steps=Math.max(1,(int)Math.ceil(Math.hypot(dx,dy)/dp(12)));for(int i=1;i<=steps;i++)dragAt(dragX+dx*i/steps,dragY+dy*i/steps);dragX=x;dragY=y;}
    private void dragAt(float x,float y){int p=grid.pointToPosition((int)x,(int)y);if(p<0||p>=visible.size()||!dragVisited.add(p))return;WaMediaStore.Entry e=visible.get(p);if(pins.contains(e.key()))return;if(dragSelect&&selection.size()<WaMediaStore.MAX_MUTATION)selection.add(e.key());else if(!dragSelect)selection.remove(e.key());refreshSelection();}
    private void refreshSelection(){
        long bytes=0;int unknown=0;for(String key:selection){WaMediaStore.Entry e=visibleByKey.get(key);if(e!=null){if(e.size<0)unknown++;else bytes=WaMediaPolicy.plus(bytes,e.size);}}
        selectedLabel.setText(selection.size()+" selected · "+WaMediaStore.bytes(bytes)+(unknown>0?" + "+unknown+" unknown":""));
        actions.setAlpha(selection.isEmpty()?.55f:1f);for(int i=0;i<grid.getChildCount();i++)if(grid.getChildAt(i) instanceof Tile)((Tile)grid.getChildAt(i)).updateSelection();
    }
    private List<WaMediaStore.Entry> selected(){List<WaMediaStore.Entry> x=new ArrayList<>();for(WaMediaStore.Entry e:visible)if(selection.contains(e.key())&&!pins.contains(e.key()))x.add(e);return x;}
    private void smart(){
        if(visible.isEmpty()){toast("Scan media first");return;}
        String[] choices={"Exact duplicates · keep oldest","Sent media only","Large files…","Older files…"};
        new AlertDialog.Builder(this).setTitle("Smart picks · selects only, skips protected").setItems(choices,(d,n)->{
            if(n==0){final List<WaMediaStore.Entry> data=new ArrayList<>(visible);run("Comparing equal-size file contents…",(cancel,p)->store.duplicates(data,cancel,p),x->{selection.clear();for(String key:x)if(!pins.contains(key)&&selection.size()<WaMediaStore.MAX_MUTATION)selection.add(key);refreshSelection();status.setText("Exact duplicate content matched; oldest and ambiguous timestamps retained.");});}
            if(n==1)pick(e->WaMediaPolicy.sent(e.account.root,e.id),"Selected files from actual Sent folders only");
            if(n==2)threshold(true);
            if(n==3)threshold(false);
        }).setNegativeButton("Cancel",null).show();
    }
    private interface Rule{boolean pick(WaMediaStore.Entry e);}
    private void pick(Rule rule,String note){selection.clear();for(WaMediaStore.Entry e:visible)if(!pins.contains(e.key())&&rule.pick(e)&&selection.size()<WaMediaStore.MAX_MUTATION)selection.add(e.key());refreshSelection();status.setText(note+" · nothing removed");}
    private void threshold(boolean large){
        EditText field=new EditText(this);field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);field.setHint(large?"Minimum MB":"Age in days");field.setText(Integer.toString(store.prefs.getInt(large?"large_mb":"age_days",large?50:90)));
        new AlertDialog.Builder(this).setTitle(large?"Select files larger than MB":"Select files older than days").setView(field)
            .setPositiveButton("Select",(d,n)->{try{int value=Integer.parseInt(field.getText().toString().trim());if(value<=0||value>(large?1000000:36500))throw new NumberFormatException();store.prefs.edit().putInt(large?"large_mb":"age_days",value).apply();
                if(large)pick(e->e.size>=value*1048576L,"Selected large media");else{long cutoff=System.currentTimeMillis()-value*86400000L;pick(e->e.modified>0&&e.modified<cutoff,"Selected media with known older timestamps");}}
                catch(NumberFormatException e){toast("Enter a valid positive number");}}).setNegativeButton("Cancel",null).show();
    }
    private void protect(WaMediaStore.Entry e){boolean state=!pins.contains(e.key());store.pin(e,state);pins=store.pins();selection.remove(e.key());refreshSelection();toast(state?"Protected — bulk operations will skip this file":"Protection removed");}
    private void protectedList(){List<WaMediaStore.Entry> list=new ArrayList<>();for(WaMediaStore.Entry e:all)if(pins.contains(e.key()))list.add(e);
        if(list.isEmpty()){message("Never delete list",pins.size()+" persistent protections saved. Open a file preview and tap Protect to add it. Unavailable protected files remain recorded.");return;}
        String[] rows=list.stream().map(WaMediaStore.Entry::location).toArray(String[]::new);new AlertDialog.Builder(this).setTitle("Protected · "+pins.size()+" saved").setItems(rows,(d,n)->openPreview(Collections.singletonList(list.get(n)),0,false)).setNegativeButton("Close",null).show();
    }
    private void openPreview(List<WaMediaStore.Entry> items,int index,boolean review){if(busy||items.isEmpty())return;if(preview!=null)preview.dismiss();preview=new WaMediaPreview(this,items,index,review);preview.show();}
    boolean isPinned(WaMediaStore.Entry e){return pins.contains(e.key());}
    void previewProtect(WaMediaStore.Entry e){protect(e);}
    void previewToggle(WaMediaStore.Entry e){toggle(e);}
    boolean isSelected(WaMediaStore.Entry e){return selection.contains(e.key());}
    WaMediaStore mediaStore(){return store;}
    private void review(){List<WaMediaStore.Entry> x=selected();if(x.isEmpty()){toast("Select files first");return;}openPreview(x,0,true);}
    void reviewActions(){
        final List<WaMediaStore.Entry> items=selected();if(items.isEmpty()){toast("No unprotected selected files");return;}
        final long size=total(items);String[] modes={"Move to temporary trash · reversible","Copy to safe folder","Move to safe folder · reversible","Create ZIP backup · keep originals"};
        new AlertDialog.Builder(this).setTitle("Reviewed "+items.size()+" selected · "+WaMediaStore.bytes(size)).setItems(modes,(d,n)->{
            if(n==0)confirmClean(items);
            else chooseSafety(items,n==1?"copy":n==2?"move":"zip");
        }).setNegativeButton("Cancel",null).show();
    }
    private long total(List<WaMediaStore.Entry> x){long sum=0;for(WaMediaStore.Entry e:x)if(e.size>=0)sum=WaMediaPolicy.plus(sum,e.size);return sum;}
    private void confirmClean(List<WaMediaStore.Entry> x){
        new AlertDialog.Builder(this).setTitle("Move "+x.size()+" selected files to Trash?")
            .setMessage("Known bytes: "+WaMediaStore.bytes(total(x))+". Each file is copied and verified in private temporary trash before removing it from WhatsApp media. No chat history or backups touched. This may not free phone space until you explicitly empty Trash. You can restore original names while the media folder is granted.")
            .setPositiveButton("Back up and clean",(d,n)->run("Moving to reversible trash…",(cancel,p)->store.clean(x,cancel,p),this::operationFinished))
            .setNegativeButton("Cancel",null).show();
    }
    private void chooseSafety(List<WaMediaStore.Entry> x,String mode){
        pendingAction=mode;pendingItems=new ArrayList<>(x);
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUri(WaMediaPolicy.AUTHORITY,"primary:Download"));
        try{startActivityForResult(i,SAFETY);}catch(RuntimeException e){pendingItems=Collections.emptyList();message("Safe folder","Android folder picker unavailable.");}
    }
    private void operationFinished(WaMediaStore.Report r){
        lastReport=r;selection.clear();status.setText(r.title+" · "+r.success+" completed, "+r.failed+" failed");
        // Remove stale listed rows from eligibility by clearing current listing; rescan is explicit.
        all=Collections.emptyList();dirs=Collections.emptyList();filter();showReport();
    }
    private void showReport(){
        if(lastReport==null){message("Cleanup report","No cleanup operation yet");return;}String report=lastReport.text();
        ScrollView scroll=new ScrollView(this);TextView t=label(report,13,text,false);t.setTextIsSelectable(true);t.setPadding(dp(14),dp(12),dp(14),dp(12));scroll.addView(t);
        new AlertDialog.Builder(this).setTitle("Cleanup report").setView(scroll).setPositiveButton("Save report",(d,n)->{
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"WhatsApp-cleanup-report-"+System.currentTimeMillis()+".txt");
            try{startActivityForResult(i,REPORT);}catch(RuntimeException e){toast("Android document picker unavailable");}
        }).setNegativeButton("Close",null).show();
    }
    private void trashMenu(){
        String[] rows={"Temporary trash / restore","Last cleanup report","Find empty media folders","WhatsApp storage help"};
        new AlertDialog.Builder(this).setTitle("Safety & cleanup").setItems(rows,(d,n)->{if(n==0)openTrash();if(n==1)showReport();if(n==2)findEmpty();if(n==3)storageHelp();}).setNegativeButton("Close",null).show();
    }
    private void openTrash(){
        run("Checking verified temporary backups…",(cancel,p)->store.holds(),list->{
            if(list.isEmpty()){message("Temporary trash","No recoverable backups. Trash only stores files explicitly backed up by this tool.");return;}
            long n=0;for(WaMediaStore.Hold h:list)n=WaMediaPolicy.plus(n,h.digest.size);
            String[] rows=new String[list.size()];boolean[] choose=new boolean[list.size()];for(int i=0;i<list.size();i++){WaMediaStore.Hold h=list.get(i);rows[i]=h.e.name+" · "+WaMediaStore.bytes(h.digest.size)+(h.removed?" · Removed from media":" · Backup retained (source uncertain)");}
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Temporary trash · "+WaMediaStore.bytes(n)).setMultiChoiceItems(rows,choose,(d,i,on)->choose[i]=on)
                .setPositiveButton("Restore selected",(d,i)->{List<WaMediaStore.Hold> picked=holdsSelected(list,choose);if(picked.isEmpty()){toast("Select backups to restore");return;}run("Restoring selected backups…",(c,p)->store.restore(picked,c,p),this::operationFinished);})
                .setNeutralButton("Permanently delete selected",(d,i)->{List<WaMediaStore.Hold> picked=holdsSelected(list,choose);if(picked.isEmpty()){toast("Select backups to delete");return;}
                    new AlertDialog.Builder(this).setTitle("Delete "+picked.size()+" private backups permanently?").setMessage("This removes the undo copies and cannot be reversed. This does not delete any additional WhatsApp media.").setPositiveButton("Permanently delete",(x,y)->run("Deleting selected private backups…",(c,p)->store.emptyTrash(picked,c),this::operationFinished)).setNegativeButton("Cancel",null).show();})
                .setNegativeButton("Close",null).create();dialog.show();
        });
    }
    private static List<WaMediaStore.Hold> holdsSelected(List<WaMediaStore.Hold> list,boolean[] chosen){List<WaMediaStore.Hold> result=new ArrayList<>();for(int i=0;i<chosen.length;i++)if(chosen[i])result.add(list.get(i));return result;}
    private void findEmpty(){
        if(dirs.isEmpty()){toast("Scan media first");return;}List<WaMediaStore.Entry> copy=new ArrayList<>(dirs);
        run("Verifying empty folders…",(cancel,p)->store.emptyFolders(copy,cancel,p),list->{
            if(list.isEmpty()){message("Empty media folders","No removable empty nested folders verified.");return;}
            String[] names=list.stream().map(WaMediaStore.Entry::location).toArray(String[]::new);boolean[] select=new boolean[names.length];
            new AlertDialog.Builder(this).setTitle("Review empty folders (optional)").setMultiChoiceItems(names,select,(d,i,on)->select[i]=on).setPositiveButton("Remove ticked empty folders",(d,i)->{
                List<WaMediaStore.Entry> chosen=new ArrayList<>();for(int j=0;j<select.length;j++)if(select[j])chosen.add(list.get(j));if(chosen.isEmpty())return;
                new AlertDialog.Builder(this).setTitle("Remove "+chosen.size()+" selected empty folders?").setMessage("Emptiness and backup restoration paths are checked again before deletion. Only Android’s nonrecursive empty-directory operation is used. Android may block direct folder removal even with a folder grant; those folders remain untouched. No files, media roots or main categories are touched.")
                    .setPositiveButton("Remove empty folders",(x,y)->run("Removing verified empty folders…",(c,p)->store.cleanFolders(chosen,c),this::operationFinished)).setNegativeButton("Cancel",null).show();
            }).setNegativeButton("Cancel",null).show();
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK){if(request==SAFETY){pendingItems=Collections.emptyList();pendingAction="";}return;}
        if(request==ACCOUNT){run("Verifying folder access…",(c,p)->{store.acceptAccount(data);return true;},r->{refreshAccountLabel();status.setText("Folder granted. Tap Scan media.");});return;}
        if(request==SAFETY){
            List<WaMediaStore.Entry> x=pendingItems;String action=pendingAction;pendingItems=Collections.emptyList();pendingAction="";
            if(x.isEmpty())return;
            run("Verifying safe destination…",(c,p)->store.destination(data),dest->{
                pendingSafetyGrant=dest;
                AlertDialog confirm=new AlertDialog.Builder(this).setTitle((action.equals("zip")?"Create verified ZIP backup":action.equals("move")?"Move to safety":"Copy to safety")+" · "+x.size()+" files")
                    .setMessage("Destination: "+DocumentsContract.getTreeDocumentId(dest)+". Existing files are never overwritten. "+(action.equals("move")?"After an exact verified copy, eligible originals go to reversible trash. Protected files remain.":"Originals remain untouched."))
                    .setPositiveButton("Confirm",(d,n)->{pendingSafetyGrant=null;run("Writing and verifying files…",(c,p)->{try{return action.equals("zip")?store.zip(x,dest,c,p):store.transfer(x,dest,action.equals("move"),c,p);}finally{store.releaseSafety(dest);}},this::operationFinished);}).setNegativeButton("Cancel",null).create();
                confirm.setOnDismissListener(d->{if(dest.equals(pendingSafetyGrant)){pendingSafetyGrant=null;store.releaseSafety(dest);}});confirm.show();
            });return;
        }
        if(request==REPORT&&lastReport!=null){
            Uri u=data==null?null:data.getData();String report=lastReport.text();
            run("Saving local cleanup report…",(c,p)->{if(u==null||!WaMediaPolicy.AUTHORITY.equals(u.getAuthority()))throw new IOException("Choose a local storage destination, not a cloud provider");
                List<String> roots=new ArrayList<>();for(WaMediaStore.Account a:store.accounts())roots.add(a.root);
                if(!WaMediaPolicy.safeDestination(DocumentsContract.getDocumentId(u),roots))throw new IOException("Choose Documents or Download, outside WhatsApp folders");
                try(OutputStream out=getContentResolver().openOutputStream(u,"w")){if(out==null)throw new IOException("Cannot write report");out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();}return true;
            },r->status.setText("Report saved locally"));
        }
    }
    private final class MediaTiles extends BaseAdapter {
        public int getCount(){return visible.size();}public Object getItem(int p){return visible.get(p);}public long getItemId(int p){return p;}
        public View getView(int pos,View convert,ViewGroup parent){
            Tile box=convert instanceof Tile?(Tile)convert:new Tile();box.bind(visible.get(pos));return box;
        }
    }
    private final class Tile extends LinearLayout{
        final ImageView art;final TextView glyph,name,meta,mark;final FrameLayout picture;
        WaMediaStore.Entry entry;String imageKey;
        Tile(){super(WhatsAppCleanerActivity.this);setOrientation(VERTICAL);setPadding(dp(7),dp(7),dp(7),dp(7));setMinimumHeight(dp(176));setClickable(true);
            picture=new FrameLayout(WhatsAppCleanerActivity.this);picture.setBackground(shape(bg,0,10));
            art=new ImageView(WhatsAppCleanerActivity.this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);picture.addView(art,new FrameLayout.LayoutParams(-1,-1));
            glyph=label("",32,accent,true);glyph.setGravity(Gravity.CENTER);picture.addView(glyph,new FrameLayout.LayoutParams(-1,-1));
            mark=label("",16,onAccent,true);mark.setGravity(Gravity.CENTER);FrameLayout.LayoutParams mm=new FrameLayout.LayoutParams(dp(38),dp(38),Gravity.TOP|Gravity.END);mm.setMargins(dp(3),dp(3),dp(3),dp(3));picture.addView(mark,mm);
            mark.setOnClickListener(v->{if(entry!=null)toggle(entry);});addView(picture,new LinearLayout.LayoutParams(-1,dp(112)));
            name=label("",13,text,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);addView(name);
            meta=label("",11,sub,false);meta.setSingleLine(true);meta.setEllipsize(android.text.TextUtils.TruncateAt.END);addView(meta);
            setOnClickListener(v->{if(entry!=null&&!dragMode)openPreview(Collections.singletonList(entry),0,false);});
            setOnLongClickListener(v->{if(entry!=null)toggle(entry);return true;});
        }
        void bind(WaMediaStore.Entry e){
            entry=e;updateSelection();
            name.setText(e.name);meta.setText(WaMediaStore.bytes(e.size)+" · "+e.account.label+(WaMediaPolicy.sent(e.account.root,e.id)?" · Sent":""));
            bindImage(e);
        }
        void updateSelection(){WaMediaStore.Entry e=entry;if(e==null)return;boolean pin=pins.contains(e.key()),chosen=selection.contains(e.key());setBackground(shape(chosen?0xffc9efdb:surface,chosen?accent:0,13));
            name.setTextColor(chosen?0xff123724:text);meta.setTextColor(chosen?0xff315d43:sub);
            mark.setText(pin?"🔒":chosen?"✓":"□");mark.setBackground(shape(pin?sub:chosen?accent:0xff3c5b4a,0,10));
            mark.setContentDescription((pin?"Protected ":chosen?"Deselect ":"Select ")+e.name);
            setContentDescription(e.name+" · "+WaMediaStore.bytes(e.size)+(pin?" · protected":""));
        }
        void bindImage(WaMediaStore.Entry e){
            imageKey=e.key()+"|"+e.modified+"|"+e.size;
            art.setImageDrawable(null);glyph.setVisibility(View.VISIBLE);glyph.setText(image(e)?"▧":video(e)?"▶":audio(e)?"♫":"▤");
            if(image(e)||video(e)){
                Bitmap b=thumbs.get(imageKey);if(b!=null){art.setImageBitmap(b);glyph.setVisibility(View.GONE);return;}
                final String key=imageKey;
                try{images.execute(()->{Bitmap got=null;
                    try{if(Build.VERSION.SDK_INT>=29)got=getContentResolver().loadThumbnail(e.uri(),new android.util.Size(240,180),null);if(got==null&&image(e))got=WaMediaPreview.image(WhatsAppCleanerActivity.this,e.uri(),240);}
                    catch(Exception ignored){}
                    if(got!=null){final Bitmap result=got;thumbs.put(key,result);main.post(()->{if(!closing&&key.equals(imageKey)){art.setImageBitmap(result);glyph.setVisibility(View.GONE);}});}
                });}catch(RejectedExecutionException ignored){}
            }
        }
    }
    @Override public void onBackPressed(){if(busy){new AlertDialog.Builder(this).setTitle("Cancel operation?").setMessage("Completed verified operations remain recorded.").setPositiveButton("Cancel work",(d,n)->{if(stop!=null)stop.set(true);}).setNegativeButton("Continue",null).show();}else super.onBackPressed();}
    @Override protected void onPause(){super.onPause();if(preview!=null)preview.pause();}
    @Override protected void onDestroy(){closing=true;if(pendingSafetyGrant!=null){store.releaseSafety(pendingSafetyGrant);pendingSafetyGrant=null;}if(stop!=null)stop.set(true);if(preview!=null)preview.dismiss();work.shutdownNow();images.shutdownNow();filterWorker.shutdownNow();thumbs.evictAll();main.removeCallbacksAndMessages(null);super.onDestroy();}
}
