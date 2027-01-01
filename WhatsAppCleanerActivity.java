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
    private int bg,surface,text,sub,accent,onAccent,line,accentTint,accentTintText;
    private boolean busy,closing,dragMode,selectMode,listMode,scanned,needsRefresh,reportPicker;
    private long revision,lastProgress;
    private volatile long filterRevision;
    private ScheduledFuture<?> pendingFilter;
    private AtomicBoolean stop;
    private LinearLayout root,controls,selectionBar,categoryStrip,emptyContent,dashboard,gallery,directionBar;
    private TextView scanCount,status,selectedLabel,actions,dragButton,cancelButton,accountLabel,empty,storageTotal,storageCounts,grantButton,accountButton,timeButton,sizeButton,sortButton,title,backButton,selectAllButton;
    private List<WaMediaStore.Source> discovered=Collections.emptyList();
    private List<String> lastScanNotes=Collections.emptyList();
    private final String[] categories={"Videos","Images","Audios","Documents","Voices","GIFs","Stickers","Other","All media","Protected only"};
    private final String[] categoryGlyphs={"▶","▧","♫","▤","◉","GIF","◇","⋯","▦","🔒"};
    private final int[] categoryColors={0xffb84d4f,0xff8b56b2,0xffad670c,0xff526fba,0xff0e806c,0xff257f8b,0xffb05d86,0xff69787b,0xff147449,0xff687354};
    private final Map<String,TextView> directionTabs=new LinkedHashMap<>();
    private String direction="All";private boolean galleryMode;
    private WaMediaStore.DuplicateIndex duplicateIndex;
    private final Map<String,TextView> categoryTabs=new LinkedHashMap<>();
    private String timeFilter="Any date",sizeFilter="Any size",sort="Newest";
    private long customDays=90;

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
        bg=dark?0xff101815:0xfff2f7f4;surface=dark?0xff1a2922:0xffffffff;text=dark?0xffeffaf3:0xff15291f;sub=dark?0xffa6c5b4:0xff536c60;accent=dark?0xff8ce5ad:0xff147449;onAccent=dark?0xff123724:0xffffffff;
        line=dark?0xff355345:0xffd3e2d9;accentTint=dark?0xff2b4d3b:0xffd7f3e2;accentTintText=dark?0xffd5ffdf:0xff174b33;
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        if(!dark)getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        createView();UpdateWatch.channel(this);UpdateWatch.ensureScheduled(this);
        // A visible tool launch scans only persisted exact media-tree permissions. No mutation.
        scan();
    }
    int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView label(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    GradientDrawable shape(int color,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    TextView button(String s,boolean primary,Runnable run){
        TextView t=label(s,13,primary?onAccent:text,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(10),dp(8),dp(10),dp(8));t.setMinHeight(dp(44));
        t.setBackground(shape(primary?accent:surface,primary?0:line,14));t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->{if(!busy)run.run();else toast("Finish or cancel the current operation first");});return t;
    }
    void weight(LinearLayout row,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);p.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(v,p);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void message(String title,String s){if(!closing)new AlertDialog.Builder(this).setTitle(title).setMessage(s).setPositiveButton("OK",null).show();}
    private void space(LinearLayout host,int dp){View v=new View(this);host.addView(v,new LinearLayout.LayoutParams(-1,dp(dp)));}
    private TextView compact(String label,Runnable action){return button(label,false,action);}
    private void createView(){
        root=column();root.setBackgroundColor(bg);root.setPadding(dp(12),dp(6),dp(12),dp(6));
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(12)+i.getSystemWindowInsetLeft(),dp(6)+i.getSystemWindowInsetTop(),dp(12)+i.getSystemWindowInsetRight(),dp(6)+i.getSystemWindowInsetBottom());return i.consumeSystemWindowInsets();
        });
        LinearLayout bar=row();backButton=compact("‹",()->{if(galleryMode)showDashboard();else finish();});backButton.setContentDescription("Back to Toolbox");bar.addView(backButton,new LinearLayout.LayoutParams(dp(46),-2));
        title=label("WhatsApp storage cleaner",20,text,true);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(dp(10),0,dp(4),0);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        selectAllButton=compact("☑",this::selectVisible);selectAllButton.setTextSize(21);selectAllButton.setContentDescription("Select visible");bar.addView(selectAllButton,new LinearLayout.LayoutParams(dp(46),-2));
        TextView more=compact("⋮",this::moreMenu);more.setTextSize(24);more.setContentDescription("More options");bar.addView(more,new LinearLayout.LayoutParams(dp(46),-2));root.addView(bar);space(root,6);

        dashboard=column();root.addView(dashboard,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout card=column();card.setPadding(dp(18),dp(13),dp(18),dp(14));
        GradientDrawable overview=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff185c43,0xff0b714f,0xff19583f});overview.setCornerRadius(dp(20));card.setBackground(overview);
        TextView caption=label("WHATSAPP MEDIA STORAGE",11,0xffd7f9e5,true);card.addView(caption);
        storageTotal=label("—",37,0xffffffff,true);storageTotal.setPadding(0,dp(3),0,0);card.addView(storageTotal);
        storageCounts=label("Looking for media folders…",14,0xffdbfdeb,false);card.addView(storageCounts);
        accountLabel=label("Checking Android access…",12,0xffbce7d0,false);accountLabel.setSingleLine(true);accountLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);card.addView(accountLabel);
        space(card,8);LinearLayout quick=row();grantButton=button("Add account",false,this::addAccount);weight(quick,grantButton);weight(quick,button("Scan media",false,this::scan));card.addView(quick);
        dashboard.addView(card);space(dashboard,10);
        LinearLayout dashboardFilter=row();TextView categoriesHeading=label("Media categories",17,text,true);dashboardFilter.addView(categoriesHeading,new LinearLayout.LayoutParams(0,-2,1));
        dashboardFilter.addView(compact("All files",()->showCategory("All media")));dashboardFilter.addView(compact("Account ▾",this::filterAccounts));dashboard.addView(dashboardFilter);space(dashboard,4);
        ScrollView categoriesScroll=new ScrollView(this);categoriesScroll.setVerticalScrollBarEnabled(false);categoriesScroll.setFillViewport(false);
        categoryStrip=column();categoryStrip.setPadding(0,0,0,dp(4));
        for(int i=0;i<categories.length;i++){
            final String type=categories[i];
            LinearLayout tab=row();tab.setGravity(Gravity.CENTER_VERTICAL);tab.setPadding(dp(12),dp(9),dp(12),dp(9));tab.setMinimumHeight(dp(64));tab.setBackground(shape(surface,line,15));
            TextView glyph=label(categoryGlyphs[i],i==5?13:23,0xffffffff,true);glyph.setGravity(Gravity.CENTER);glyph.setBackground(shape(categoryColors[i],0,22));tab.addView(glyph,new LinearLayout.LayoutParams(dp(44),dp(44)));
            LinearLayout details=column();details.setPadding(dp(12),0,0,0);TextView head=label(type,15,text,true);details.addView(head);
            TextView value=label("—",12,sub,false);value.setTag("count");details.addView(value);tab.addView(details,new LinearLayout.LayoutParams(0,-2,1));
            TextView chevron=label("›",24,sub,false);chevron.setGravity(Gravity.CENTER);tab.addView(chevron,new LinearLayout.LayoutParams(dp(28),-2));
            tab.setTag(type);tab.setContentDescription(type);tab.setClickable(true);tab.setFocusable(true);
            tab.setOnClickListener(v->{if(!busy)showCategory(type);else toast("Finish or cancel the current operation first");});
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.bottomMargin=dp(6);categoryStrip.addView(tab,params);categoryTabs.put(type,value);
        }
        categoriesScroll.addView(categoryStrip);dashboard.addView(categoriesScroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView privacy=label("Only authorized shared media. Tap a category to review; nothing is deleted automatically.",11,sub,false);privacy.setPadding(dp(3),dp(4),dp(3),0);dashboard.addView(privacy);

        gallery=column();root.addView(gallery,new LinearLayout.LayoutParams(-1,0,1));
        directionBar=row();for(String text:new String[]{"All","Received","Sent","Duplicates"}){
            TextView t=button(text,false,()->chooseDirection(text));directionTabs.put(text,t);weight(directionBar,t);
        }gallery.addView(directionBar);space(gallery,5);
        LinearLayout filters=row();accountButton=compact("Account ▾",this::filterAccounts);timeButton=compact("Time ▾",this::filterTime);sizeButton=compact("Size ▾",this::filterSize);sortButton=compact("Sort ▾",this::filterSort);
        weight(filters,accountButton);weight(filters,timeButton);weight(filters,sizeButton);weight(filters,sortButton);gallery.addView(filters);
        search=new EditText(this);search.setTextColor(text);search.setHintTextColor(sub);search.setTextSize(14);search.setSingleLine(true);search.setHint("Search media");search.setContentDescription("Search WhatsApp media");search.setPadding(dp(12),dp(7),dp(12),dp(7));search.setBackground(shape(surface,line,14));
        LinearLayout searchRow=row();searchRow.addView(search,new LinearLayout.LayoutParams(0,dp(44),1));
        TextView picks=compact("Smart picks ▾",this::smart);LinearLayout.LayoutParams pickp=new LinearLayout.LayoutParams(-2,-2);pickp.leftMargin=dp(6);searchRow.addView(picks,pickp);gallery.addView(searchRow);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){if(!busy){selection.clear();filter();}}public void afterTextChanged(Editable e){}});
        scanCount=label("Checking authorized folders…",12,sub,false);scanCount.setPadding(dp(4),dp(5),0,dp(3));gallery.addView(scanCount);
        FrameLayout content=new FrameLayout(this);
        grid=new GridView(this){@Override public boolean dispatchTouchEvent(MotionEvent event){if(dragMode&&!busy)return dragTouch(event);return super.dispatchTouchEvent(event);}};
        grid.setNumColumns(defaultColumns());grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setVerticalSpacing(dp(4));grid.setHorizontalSpacing(dp(4));grid.setClipToPadding(false);grid.setPadding(0,dp(4),0,dp(4));tiles=new MediaTiles();grid.setAdapter(tiles);
        content.addView(grid,new FrameLayout.LayoutParams(-1,-1));emptyContent=column();emptyContent.setGravity(Gravity.CENTER);emptyContent.setPadding(dp(20),dp(12),dp(20),dp(12));
        TextView emptyGlyph=label("▦",38,accent,true);emptyGlyph.setGravity(Gravity.CENTER);emptyContent.addView(emptyGlyph);
        empty=label("Checking media access…",15,sub,false);empty.setGravity(Gravity.CENTER);empty.setPadding(0,dp(6),0,dp(12));emptyContent.addView(empty);
        TextView access=button("Find or grant media folder",true,this::addAccount);access.setTag("emptyAccess");emptyContent.addView(access);
        content.addView(emptyContent,new FrameLayout.LayoutParams(-1,-1));grid.setEmptyView(emptyContent);
        gallery.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        selectionBar=column();selectionBar.setPadding(dp(7),dp(5),dp(7),dp(5));selectionBar.setBackground(shape(surface,line,16));
        selectedLabel=label("0 selected",15,text,true);LinearLayout selectHead=row();selectHead.addView(selectedLabel,new LinearLayout.LayoutParams(0,-2,1));
        TextView done=compact("Done",()->{selection.clear();dragMode=false;selectMode=false;dragButton.setText("Drag select: off");refreshSelection();});selectHead.addView(done);selectionBar.addView(selectHead);
        LinearLayout selectionControls=row();dragButton=compact("Drag select: off",()->{dragMode=!dragMode;dragButton.setText("Drag select: "+(dragMode?"on":"off"));toast(dragMode?"Drag across tiles to tick or untick. Turn off to scroll.":"Normal scrolling restored");});
        weight(selectionControls,dragButton);weight(selectionControls,compact("Clear selection",()->{selection.clear();refreshSelection();}));selectionBar.addView(selectionControls);
        actions=button("Review selected",true,this::review);selectionBar.addView(actions,new LinearLayout.LayoutParams(-1,-2));gallery.addView(selectionBar);
        status=label("Checking Android folder access. No automatic deletion.",11,sub,false);status.setPadding(dp(4),dp(2),0,0);status.setMaxLines(2);root.addView(status);
        cancelButton=button("Cancel operation",false,()->{});cancelButton.setOnClickListener(v->{if(stop!=null){stop.set(true);status.setText("Canceling safely…");}});cancelButton.setVisibility(View.GONE);root.addView(cancelButton);
        setContentView(root);root.requestApplyInsets();refreshAccountLabel();showDashboard();
    }
    private void showDashboard(){
        if(busy){toast("Finish or cancel the current operation first");return;}
        galleryMode=false;gallery.setVisibility(View.GONE);dashboard.setVisibility(View.VISIBLE);title.setText("WhatsApp storage cleaner");backButton.setContentDescription("Back to Toolbox");selectAllButton.setVisibility(View.GONE);
        selection.clear();selectMode=false;dragMode=false;dragButton.setText("Drag select: off");typeFilter="All media";direction="All";timeFilter="Any date";sizeFilter="Any size";sort="Newest";search.setText("");filter();
    }
    private void showCategory(String type){
        galleryMode=true;dashboard.setVisibility(View.GONE);gallery.setVisibility(View.VISIBLE);title.setText(type);backButton.setContentDescription("Back to categories");selectAllButton.setVisibility(View.VISIBLE);selection.clear();selectMode=false;dragMode=false;direction="All";typeFilter=type;timeFilter="Any date";sizeFilter="Any size";sort="Newest";listMode=!(type.equals("Images")||type.equals("Videos")||type.equals("GIFs")||type.equals("Stickers")||type.equals("All media"));grid.setNumColumns(defaultColumns());search.setText("");filter();
    }
    private void chooseDirection(String d){
        if(d.equals("Duplicates")&&duplicateIndex==null){
            if(all.isEmpty()){toast("Scan authorized media first");return;}
            final List<WaMediaStore.Entry> files=new ArrayList<>(all);
            run("Verifying duplicate file contents…",(c,p)->store.duplicateIndex(files,c,p),result->{duplicateIndex=result;direction=d;selection.clear();filter();status.setText("Verified exact duplicate groups · oldest and protected files kept");});
        }else{direction=d;selection.clear();filter();}
    }
    private boolean eligible(WaMediaStore.Entry e){return !pins.contains(e.key())&&(!direction.equals("Duplicates")||(duplicateIndex!=null&&duplicateIndex.removable.contains(e.key())));}
    private void selectVisible(){selectMode=true;for(WaMediaStore.Entry e:visible)if(eligible(e)&&selection.size()<WaMediaStore.MAX_MUTATION)selection.add(e.key());refreshSelection();}
    private int defaultColumns(){return listMode?1:getResources().getConfiguration().screenWidthDp>=720?5:getResources().getConfiguration().screenWidthDp>=500?4:getResources().getConfiguration().screenWidthDp>=300?3:2;}
    @Override public void onConfigurationChanged(Configuration config){super.onConfigurationChanged(config);if(grid!=null){grid.setNumColumns(defaultColumns());tiles.notifyDataSetChanged();}}
    private void moreMenu(){
        String[] options={"Accounts","Scan media","Select files","Media type filter","Protected","Trash / report","WhatsApp storage help"};
        new AlertDialog.Builder(this).setTitle("More options").setItems(options,(d,n)->{
            if(n==0)accounts();if(n==1)scan();if(n==2){if(!galleryMode)showCategory("All media");selectMode=true;refreshSelection();}if(n==3)filterTypes();if(n==4)protectedList();if(n==5)trashMenu();if(n==6)storageHelp();
        }).setNegativeButton("Close",null).show();
    }
    private void refreshAccountLabel(){
        List<WaMediaStore.Account> a=store.accounts();int available=0;for(WaMediaStore.Account x:a)if(store.granted(x.tree,false))available++;
        accountLabel.setText(available+" granted media folder"+(available==1?"":"s")+(available<a.size()?" · "+(a.size()-available)+" permission missing":"")+(accountFilter.isEmpty()?"":" · Selected account"));
        if(a.isEmpty()&&scanned)accountLabel.setText("First access required · Android folder permission");
    }
    private void chooseRoot(String id){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if(id!=null)i.putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUri(WaMediaPolicy.AUTHORITY,id));
        try{startActivityForResult(i,ACCOUNT);}catch(RuntimeException e){message("Folder access","Android folder picker unavailable. Use WhatsApp's own Manage storage screen.");}
    }
    private void addAccount(){
        // Exact modern paths first, then detected distinct legacy/storage-volume roots, never a broad search.
        final ArrayList<String> roots=new ArrayList<>();final ArrayList<String> rows=new ArrayList<>();
        roots.add("primary:Android/media/com.whatsapp/WhatsApp/Media");rows.add("WhatsApp · Android/media/com.whatsapp/WhatsApp/Media");
        roots.add("primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media");rows.add("WhatsApp Business · Android/media/com.whatsapp.w4b/WhatsApp Business/Media");
        for(WaMediaStore.Source source:discovered)if(!roots.contains(source.root)){
            roots.add(source.root);rows.add(source.title()+(source.granted?" · Authorized":source.detected?" · Detected":" · Possible location"));
        }
        final int manual=roots.size();rows.add("Second / legacy WhatsApp Media folder");rows.add("Open WhatsApp storage help");
        new AlertDialog.Builder(this).setTitle("Allow media folder access").setItems(rows.toArray(new String[0]),(d,n)->{
            if(n==manual+1){storageHelp();return;}
            chooseRoot(n==manual?null:roots.get(n));
        }).setNegativeButton("Cancel",null).show();
    }
    private void accounts(){
        List<WaMediaStore.Account> list=store.accounts();if(list.isEmpty()){addAccount();return;}
        String[] items=new String[list.size()+1];for(int i=0;i<list.size();i++){WaMediaStore.Account a=list.get(i);items[i]=a.title()+"\n"+(store.granted(a.tree,true)?"Read & write":store.granted(a.tree,false)?"Read-only":"Permission missing");}items[list.size()]="Add another account";
        new AlertDialog.Builder(this).setTitle("Media folders").setItems(items,(d,n)->{
            if(n==list.size()){addAccount();return;}WaMediaStore.Account a=list.get(n);
            new AlertDialog.Builder(this).setTitle(a.label).setMessage(a.root+"\nRemoving the folder permission never deletes media. Trash restoration requires granting that original folder again.")
            .setPositiveButton("Remove access",(x,y)->{store.forget(a);selection.clear();all=Collections.emptyList();dirs=Collections.emptyList();accountFilter="";filter();refreshAccountLabel();scan();}).setNeutralButton("Grant again",(x,y)->addAccount()).setNegativeButton("Cancel",null).show();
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
        final List<WaMediaStore.Account> a=store.accounts();if(a.isEmpty()){addAccount();return;}String[] rows=new String[a.size()+1];rows[0]="All accounts";for(int i=0;i<a.size();i++)rows[i+1]=a.get(i).title();
        new AlertDialog.Builder(this).setTitle("Show account").setItems(rows,(d,n)->{accountFilter=n==0?"":a.get(n-1).tree.toString();selection.clear();filter();refreshAccountLabel();}).setNegativeButton("Cancel",null).show();
    }
    private void filterTypes(){
        new AlertDialog.Builder(this).setTitle("Media type").setItems(categories,(d,n)->showCategory(categories[n])).setNegativeButton("Cancel",null).show();
    }
    private void filterTime(){
        final String[] items={"Any date","Today","Last 7 days","Last 30 days","Older than 30 days","Unknown date","Older than custom days…"};
        new AlertDialog.Builder(this).setTitle("Filter by date").setItems(items,(d,n)->{
            if(n==items.length-1){
                EditText input=new EditText(this);input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);input.setText(Long.toString(customDays));input.setHint("Days");
                new AlertDialog.Builder(this).setTitle("Older than how many days?").setView(input).setPositiveButton("Apply",(a,b)->{
                    try{long days=Long.parseLong(input.getText().toString());if(days<1||days>36500)throw new NumberFormatException();customDays=days;timeFilter="Older than custom";selection.clear();filter();}catch(NumberFormatException bad){toast("Enter 1–36500 days");}
                }).setNegativeButton("Cancel",null).show();
            }else{timeFilter=items[n];selection.clear();filter();}
        }).setNegativeButton("Cancel",null).show();
    }
    private void filterSize(){
        final String[] items={"Any size","Under 1 MB","1–10 MB","10–50 MB","50 MB and above","Unknown size"};
        new AlertDialog.Builder(this).setTitle("Filter by file size").setItems(items,(d,n)->{sizeFilter=items[n];selection.clear();filter();}).setNegativeButton("Cancel",null).show();
    }
    private void filterSort(){
        final String[] opts={"Newest","Oldest","Largest","Smallest","Name A–Z",listMode?"Thumbnail grid":"Detailed list"};
        new AlertDialog.Builder(this).setTitle("Sort and view").setItems(opts,(d,n)->{
            if(n==5){listMode=!listMode;grid.setNumColumns(defaultColumns());tiles.notifyDataSetChanged();}
            else sort=opts[n];filter();
        }).setNegativeButton("Cancel",null).show();
    }
    static boolean image(WaMediaStore.Entry e){return e.mime.startsWith("image/");}
    static boolean video(WaMediaStore.Entry e){return e.mime.startsWith("video/");}
    static boolean audio(WaMediaStore.Entry e){String n=e.name.toLowerCase(Locale.ROOT);return e.mime.startsWith("audio/")||n.endsWith(".opus")||n.endsWith(".ogg")||n.endsWith(".m4a")||n.endsWith(".aac");}
    static String mediaCategory(WaMediaStore.Entry e){
        String rel=e.relative().toLowerCase(Locale.ROOT),name=e.name.toLowerCase(Locale.ROOT);
        String folder=rel.substring(0,Math.max(0,rel.indexOf('/')));
        if(folder.contains("stickers"))return "Stickers";
        if(folder.contains("animated gifs")||name.endsWith(".gif")||e.mime.equals("image/gif"))return "GIFs";
        if(folder.contains("voice notes"))return "Voices";
        if(folder.contains("documents"))return "Documents";
        if(image(e))return "Images";if(video(e))return "Videos";if(audio(e))return "Audios";
        if(e.mime.startsWith("text/")||e.mime.startsWith("application/")&&!e.mime.equals("application/octet-stream")||
                name.matches(".*\\.(pdf|docx?|xlsx?|pptx?|txt|rtf|csv|odt|zip|apk)"))return "Documents";
        return "Other";
    }
    private boolean type(WaMediaStore.Entry e,String f,Set<String> protectedSet){return f.equals("All media")||f.equals("Protected only")&&protectedSet.contains(e.key())||mediaCategory(e).equals(f);}
    private static long midnight(int days){Calendar cal=Calendar.getInstance();cal.set(Calendar.HOUR_OF_DAY,0);cal.set(Calendar.MINUTE,0);cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);cal.add(Calendar.DAY_OF_YEAR,-days);return cal.getTimeInMillis();}
    private static boolean dateMatches(WaMediaStore.Entry e,String f,long today,long week,long month,long custom){
        if(f.equals("Any date"))return true;if(f.equals("Unknown date"))return e.modified<=0;if(e.modified<=0)return false;
        switch(f){case "Today":return e.modified>=today;case "Last 7 days":return e.modified>=week;case "Last 30 days":return e.modified>=month;case "Older than 30 days":return e.modified<month;case "Older than custom":return e.modified<custom;default:return true;}
    }
    private static boolean sizeMatches(WaMediaStore.Entry e,String f){
        long m=1048576L;if(f.equals("Any size"))return true;if(f.equals("Unknown size"))return e.size<0;if(e.size<0)return false;
        switch(f){case "Under 1 MB":return e.size<m;case "1–10 MB":return e.size>=m&&e.size<10*m;case "10–50 MB":return e.size>=10*m&&e.size<50*m;case "50 MB and above":return e.size>=50*m;default:return true;}
    }
    private static final class Count{long bytes;int count,unknown;void add(WaMediaStore.Entry e){count++;if(e.size<0)unknown++;else bytes=WaMediaPolicy.plus(bytes,e.size);}String total(){return WaMediaStore.bytes(bytes)+(unknown>0?" + "+unknown+" unknown":"");}}
    private void updateFilterLabels(){
        accountButton.setText(accountFilter.isEmpty()?"Account ▾":"1 account ▾");timeButton.setText(timeFilter.equals("Any date")?"Time ▾":"Time ✓");sizeButton.setText(sizeFilter.equals("Any size")?"Size ▾":"Size ✓");sortButton.setText("Sort ▾");
        timeButton.setContentDescription("Time filter · "+timeFilter+(timeFilter.equals("Older than custom")?" "+customDays+" days":""));sizeButton.setContentDescription("Size filter · "+sizeFilter);
        for(Map.Entry<String,TextView> t:directionTabs.entrySet()){boolean active=t.getKey().equals(direction);t.getValue().setBackground(shape(active?accent:surface,active?0:line,14));t.getValue().setTextColor(active?onAccent:text);t.getValue().setSelected(active);}
    }
    private void filter(){
        visible.clear();visibleByKey.clear();tiles.notifyDataSetChanged();refreshSelection();updateFilterLabels();
        final long token=++filterRevision;final List<WaMediaStore.Entry> data=all;final String account=accountFilter,kind=typeFilter,q=search.getText().toString().trim().toLowerCase(Locale.ROOT),when=timeFilter,howBig=sizeFilter,order=sort,dir=direction;
        final Set<String> protectedSet=new HashSet<>(pins);
        final WaMediaStore.DuplicateIndex dup=duplicateIndex;
        final long today=midnight(0),week=midnight(6),month=midnight(29),custom=System.currentTimeMillis()-customDays*86400000L;
        if(pendingFilter!=null)pendingFilter.cancel(true);
        pendingFilter=filterWorker.schedule(()->{
            ArrayList<WaMediaStore.Entry> filtered=new ArrayList<>();Map<String,Count> totals=new HashMap<>();
            for(String k:categories)totals.put(k,new Count());
            for(WaMediaStore.Entry e:data){
                if(Thread.currentThread().isInterrupted()||token!=filterRevision)return;
                if(!account.isEmpty()&&!account.equals(e.account.tree.toString()))continue;
                totals.get("All media").add(e);totals.get(mediaCategory(e)).add(e);if(protectedSet.contains(e.key()))totals.get("Protected only").add(e);
                if(!type(e,kind,protectedSet)||!dateMatches(e,when,today,week,month,custom)||!sizeMatches(e,howBig))continue;
                if(dir.equals("Sent")&&!WaMediaPolicy.sent(e.account.root,e.id)||dir.equals("Received")&&!WaMediaPolicy.received(e.account.root,e.id)||dir.equals("Duplicates")&&(dup==null||!dup.counts.containsKey(e.key())))continue;
                if(q.isEmpty()||e.name.toLowerCase(Locale.ROOT).contains(q)||e.relative().toLowerCase(Locale.ROOT).contains(q))filtered.add(e);
            }
            filtered.sort((a,b)->{int by=0;
                switch(order){case "Oldest":by=Long.compare(a.modified<=0?Long.MAX_VALUE:a.modified,b.modified<=0?Long.MAX_VALUE:b.modified);break;
                    case "Largest":by=Long.compare(b.size,a.size);break;case "Smallest":by=Long.compare(a.size<0?Long.MAX_VALUE:a.size,b.size<0?Long.MAX_VALUE:b.size);break;
                    case "Name A–Z":by=a.name.compareToIgnoreCase(b.name);break;default:by=Long.compare(b.modified,a.modified);}
                return by!=0?by:a.name.compareToIgnoreCase(b.name);
            });
            Count shown=new Count();for(WaMediaStore.Entry e:filtered)shown.add(e);
            main.post(()->{
                if(closing||token!=filterRevision)return;
                visible.clear();visible.addAll(filtered);visibleByKey.clear();for(WaMediaStore.Entry e:filtered)visibleByKey.put(e.key(),e);tiles.notifyDataSetChanged();
                boolean authorized=false;for(WaMediaStore.Account a:store.accounts())if(store.granted(a.tree,false)){authorized=true;break;}
                Count total=totals.get("All media");storageTotal.setText(scanned&&authorized?total.total():"—");
                storageCounts.setText(scanned?(authorized?total.count+" files found · authorized folders":"Grant a media folder once to scan documents and media"):"Looking for media folders…");
                for(Map.Entry<String,TextView> tab:categoryTabs.entrySet()){Count n=totals.get(tab.getKey());tab.getValue().setText(scanned&&authorized?n.count+" files · "+n.total():"Not scanned yet");}
                scanCount.setText(shown.count+" visible · "+shown.total()+(dir.equals("Received")?" · folder-based":dir.equals("Duplicates")?" · exact copies":"")+" · "+order);
                empty.setText(!scanned?"Scanning authorized folders…":!authorized?"No readable media folder yet. Android requires one-time folder access.":all.isEmpty()?"No media files found in authorized folders.":"No files match these filters.");
                View access=emptyContent.findViewWithTag("emptyAccess");if(access!=null)access.setVisibility(scanned&&!authorized?View.VISIBLE:View.GONE);refreshSelection();
            });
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
            }catch(Exception e){main.post(()->{if(!closing&&generation==revision){finishWork();status.setText(WaMediaStore.error(e));if(reportPicker){reportPicker=false;refreshAfterReport();}}});}
        });
    }
    private void finishWork(){busy=false;stop=null;cancelButton.setVisibility(View.GONE);grid.setEnabled(true);search.setEnabled(true);}
    private void scan(){
        selection.clear();lastScanNotes=Collections.emptyList();status.setOnClickListener(null);duplicateIndex=null;all=Collections.emptyList();dirs=Collections.emptyList();scanned=false;filter();run("Scanning authorized WhatsApp media…",store::scan,r->{
            all=Collections.unmodifiableList(r.files);dirs=Collections.unmodifiableList(r.directories);discovered=Collections.unmodifiableList(r.sources);pins=store.pins();scanned=true;
            if(direction.equals("Duplicates"))direction="All";
            refreshAccountLabel();filter();
            boolean hasGrant=false,detected=false;for(WaMediaStore.Source source:r.sources){hasGrant|=source.granted;detected|=source.detected&&!source.granted;}
            status.setText(r.partial?"Scan partial · "+r.notes.size()+" folder/access issues; see Accounts":hasGrant?"Scan complete. Select items to review.":detected?"WhatsApp folder detected · Allow access to scan its contents":"Known WhatsApp locations · Allow folder access to scan media.");
            if(r.partial&&!r.notes.isEmpty()){lastScanNotes=Collections.unmodifiableList(new ArrayList<>(r.notes));status.setText("Scan partial · "+r.notes.size()+" issues · tap for details");status.setOnClickListener(v->{StringBuilder details=new StringBuilder("Only authorized readable media was listed. Some folders could not be read.\n");for(int i=0;i<Math.min(20,lastScanNotes.size());i++)details.append("\n").append(lastScanNotes.get(i));message("Scan limitations",details.toString());});}
        });
    }
    private void toggle(WaMediaStore.Entry e){if(busy)return;if(!eligible(e)){toast(pins.contains(e.key())?"Protected item — remove protection explicitly first":"Oldest or uncertain duplicate retained");return;}selectMode=true;if(!selection.remove(e.key())&&selection.size()<WaMediaStore.MAX_MUTATION)selection.add(e.key());refreshSelection();}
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
    private void dragAt(float x,float y){int p=grid.pointToPosition((int)x,(int)y);if(p<0||p>=visible.size()||!dragVisited.add(p))return;WaMediaStore.Entry e=visible.get(p);if(!eligible(e))return;if(dragSelect&&selection.size()<WaMediaStore.MAX_MUTATION)selection.add(e.key());else if(!dragSelect)selection.remove(e.key());refreshSelection();}
    private void refreshSelection(){
        long bytes=0;int unknown=0;for(String key:selection){WaMediaStore.Entry e=visibleByKey.get(key);if(e!=null){if(e.size<0)unknown++;else bytes=WaMediaPolicy.plus(bytes,e.size);}}
        selectedLabel.setText(selection.size()+" selected · "+WaMediaStore.bytes(bytes)+(unknown>0?" + "+unknown+" unknown":""));selectionBar.setVisibility(galleryMode&&(selectMode||dragMode||!selection.isEmpty())?View.VISIBLE:View.GONE);
        actions.setAlpha(selection.isEmpty()?.55f:1f);for(int i=0;i<grid.getChildCount();i++)if(grid.getChildAt(i) instanceof Tile)((Tile)grid.getChildAt(i)).updateSelection();
    }
    private List<WaMediaStore.Entry> selected(){List<WaMediaStore.Entry> x=new ArrayList<>();for(WaMediaStore.Entry e:visible)if(selection.contains(e.key())&&eligible(e))x.add(e);return x;}
    private void smart(){
        if(visible.isEmpty()){toast("Scan media first");return;}
        String[] choices={"Exact duplicates · keep oldest","Sent media only","Large files…","Older files…"};
        new AlertDialog.Builder(this).setTitle("Smart picks · selects only, skips protected").setItems(choices,(d,n)->{
            if(n==0){final List<WaMediaStore.Entry> data=new ArrayList<>(visible);run("Comparing equal-size file contents…",(cancel,p)->store.duplicates(data,cancel,p),x->{selection.clear();for(String key:x)if(visibleByKey.containsKey(key)&&eligible(visibleByKey.get(key))&&selection.size()<WaMediaStore.MAX_MUTATION)selection.add(key);selectMode=true;refreshSelection();status.setText("Exact duplicate content matched; oldest and ambiguous timestamps retained.");});}
            if(n==1)pick(e->WaMediaPolicy.sent(e.account.root,e.id),"Selected files from actual Sent folders only");
            if(n==2)threshold(true);
            if(n==3)threshold(false);
        }).setNegativeButton("Cancel",null).show();
    }
    private interface Rule{boolean pick(WaMediaStore.Entry e);}
    private void pick(Rule rule,String note){selection.clear();for(WaMediaStore.Entry e:visible)if(eligible(e)&&rule.pick(e)&&selection.size()<WaMediaStore.MAX_MUTATION)selection.add(e.key());selectMode=true;refreshSelection();status.setText(note+" · nothing removed");}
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
        lastReport=r;needsRefresh=true;selection.clear();status.setText(r.title+" · "+r.success+" completed, "+r.failed+" failed");
        // Remove stale listed rows immediately; rescan after the cleanup report is closed.
        all=Collections.emptyList();dirs=Collections.emptyList();duplicateIndex=null;scanned=false;filter();showReport();
    }
    private void showReport(){
        if(lastReport==null){message("Cleanup report","No cleanup operation yet");return;}String report=lastReport.text();
        ScrollView scroll=new ScrollView(this);TextView t=label(report,13,text,false);t.setTextIsSelectable(true);t.setPadding(dp(14),dp(12),dp(14),dp(12));scroll.addView(t);
        AlertDialog reportDialog=new AlertDialog.Builder(this).setTitle("Cleanup report").setView(scroll).setPositiveButton("Save report",(d,n)->{
            reportPicker=true;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"WhatsApp-cleanup-report-"+System.currentTimeMillis()+".txt");
            try{startActivityForResult(i,REPORT);}catch(RuntimeException e){reportPicker=false;toast("Android document picker unavailable");}
        }).setNegativeButton("Close",null).create();reportDialog.setOnDismissListener(d->refreshAfterReport());reportDialog.show();
    }
    private void refreshAfterReport(){if(needsRefresh&&!reportPicker&&!busy&&!closing){needsRefresh=false;scan();}}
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
        if(result!=RESULT_OK){if(request==SAFETY){pendingItems=Collections.emptyList();pendingAction="";}if(request==REPORT){reportPicker=false;refreshAfterReport();}return;}
        if(request==ACCOUNT){run("Verifying folder access…",(c,p)->{store.acceptAccount(data);return true;},r->{refreshAccountLabel();scan();});return;}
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
            },r->{reportPicker=false;status.setText("Report saved locally");refreshAfterReport();});
        }
    }
    private final class MediaTiles extends BaseAdapter {
        public int getCount(){return visible.size();}public Object getItem(int p){return visible.get(p);}public long getItemId(int p){return p;}
        public View getView(int pos,View convert,ViewGroup parent){
            Tile box=convert instanceof Tile?(Tile)convert:new Tile();box.bind(visible.get(pos));return box;
        }
    }
    private final class Tile extends LinearLayout{
        final ImageView art;final TextView glyph,name,meta,mark,sizeBadge,dupeBadge;final FrameLayout picture;final LinearLayout details;
        WaMediaStore.Entry entry;String imageKey;boolean configured,configuredList;
        Tile(){super(WhatsAppCleanerActivity.this);setClickable(true);
            picture=new FrameLayout(WhatsAppCleanerActivity.this);picture.setBackground(shape(surface,line,10));picture.setClipToOutline(true);
            art=new ImageView(WhatsAppCleanerActivity.this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);picture.addView(art,new FrameLayout.LayoutParams(-1,-1));
            glyph=label("",29,accent,true);glyph.setGravity(Gravity.CENTER);picture.addView(glyph,new FrameLayout.LayoutParams(-1,-1));
            sizeBadge=label("",11,0xffffffff,true);sizeBadge.setGravity(Gravity.CENTER);sizeBadge.setPadding(dp(3),dp(3),dp(3),dp(3));sizeBadge.setBackgroundColor(0xcc17281e);
            picture.addView(sizeBadge,new FrameLayout.LayoutParams(-1,dp(23),Gravity.BOTTOM));
            dupeBadge=label("",11,0xffffffff,true);dupeBadge.setGravity(Gravity.CENTER);dupeBadge.setBackground(shape(0xffb53d4a,0,14));FrameLayout.LayoutParams dd=new FrameLayout.LayoutParams(dp(27),dp(27),Gravity.TOP|Gravity.START);dd.setMargins(dp(3),dp(3),0,0);picture.addView(dupeBadge,dd);
            mark=label("",17,0xffffffff,true);mark.setGravity(Gravity.CENTER);
            mark.setOnClickListener(v->{if(entry!=null)toggle(entry);});
            details=column();name=label("",12,text,true);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);details.addView(name);
            meta=label("",10,sub,false);meta.setMaxLines(2);meta.setEllipsize(android.text.TextUtils.TruncateAt.END);details.addView(meta);
            setOnClickListener(v->{if(entry!=null&&!dragMode)openPreview(Collections.singletonList(entry),0,false);});
            setOnLongClickListener(v->{if(entry!=null)toggle(entry);return true;});
        }
        void layoutTile(){
            if(configured&&configuredList==listMode)return;
            configured=true;configuredList=listMode;removeAllViews();if(mark.getParent() instanceof ViewGroup)((ViewGroup)mark.getParent()).removeView(mark);
            if(listMode){
                setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(7),dp(6),dp(7),dp(6));setMinimumHeight(dp(73));
                addView(picture,new LinearLayout.LayoutParams(dp(57),dp(57)));sizeBadge.setVisibility(View.GONE);
                details.setPadding(dp(11),0,dp(4),0);name.setTextSize(14);meta.setTextSize(11);addView(details,new LinearLayout.LayoutParams(0,-2,1));
                addView(mark,new LinearLayout.LayoutParams(dp(46),dp(46)));
            }else{
                setOrientation(VERTICAL);setGravity(Gravity.TOP);setPadding(dp(3),dp(3),dp(3),dp(4));setMinimumHeight(dp(112));
                int side=Math.max(70,(getResources().getConfiguration().screenWidthDp-34)/defaultColumns()-7);
                addView(picture,new LinearLayout.LayoutParams(-1,dp(side)));sizeBadge.setVisibility(View.VISIBLE);
                FrameLayout.LayoutParams mm=new FrameLayout.LayoutParams(dp(38),dp(38),Gravity.TOP|Gravity.END);mm.setMargins(0,dp(1),dp(1),0);picture.addView(mark,mm);
                details.setPadding(dp(3),dp(3),dp(3),0);name.setTextSize(11);meta.setTextSize(10);addView(details,new LinearLayout.LayoutParams(-1,-2));
            }
        }
        void bind(WaMediaStore.Entry e){
            entry=e;layoutTile();updateSelection();
            name.setText(e.name);String date=e.modified>0?java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(new Date(e.modified)):"Unknown date";
            meta.setText(listMode?WaMediaStore.bytes(e.size)+" · "+date+"\n"+e.account.label+(WaMediaPolicy.sent(e.account.root,e.id)?" · Sent":""):date);
            sizeBadge.setText(WaMediaStore.bytes(e.size));
            Integer group=duplicateIndex==null?null:duplicateIndex.counts.get(e.key());dupeBadge.setVisibility(direction.equals("Duplicates")&&group!=null?View.VISIBLE:View.GONE);
            if(group!=null){dupeBadge.setText(Integer.toString(group));dupeBadge.setContentDescription(group+" exact copies");}
            bindImage(e);
        }
        void updateSelection(){WaMediaStore.Entry e=entry;if(e==null)return;boolean pin=pins.contains(e.key()),chosen=selection.contains(e.key()),allowed=eligible(e);setBackground(shape(chosen?accentTint:surface,chosen?accent:line,12));
            name.setTextColor(chosen?accentTintText:text);meta.setTextColor(chosen?accentTintText:sub);
            mark.setText(pin?"🔒":!allowed?"KEEP":chosen?"✓":"□");mark.setTextSize(!allowed&&!pin?9:17);mark.setBackground(shape(pin||!allowed?sub:chosen?accent:0x99354a3b,0,12));mark.setTextColor(chosen?onAccent:0xffffffff);
            mark.setContentDescription((pin?"Protected ":!allowed?"Retained duplicate ":chosen?"Deselect ":"Select ")+e.name);
            setContentDescription(e.name+" · "+WaMediaStore.bytes(e.size)+(pin?" · protected":!allowed?" · retained duplicate":""));
        }
        void bindImage(WaMediaStore.Entry e){
            imageKey=e.key()+"|"+e.modified+"|"+e.size;
            art.setImageDrawable(null);glyph.setVisibility(View.VISIBLE);glyph.setText(image(e)?"▧":video(e)?"▶":audio(e)?"♫":"▤");
            if(image(e)||video(e)){
                Bitmap b=thumbs.get(imageKey);if(b!=null){art.setImageBitmap(b);glyph.setVisibility(View.GONE);return;}
                final String key=imageKey;
                try{images.execute(()->{Bitmap got=null;
                    try{if(Build.VERSION.SDK_INT>=29)got=getContentResolver().loadThumbnail(e.uri(),new android.util.Size(240,240),null);if(got==null&&image(e))got=WaMediaPreview.image(WhatsAppCleanerActivity.this,e.uri(),240);}
                    catch(Exception ignored){}
                    if(got!=null){final Bitmap result=got;thumbs.put(key,result);main.post(()->{if(!closing&&key.equals(imageKey)){art.setImageBitmap(result);glyph.setVisibility(View.GONE);}});}
                });}catch(RejectedExecutionException ignored){}
            }
        }
    }
    @Override public void onBackPressed(){if(busy){new AlertDialog.Builder(this).setTitle("Cancel operation?").setMessage("Completed verified operations remain recorded.").setPositiveButton("Cancel work",(d,n)->{if(stop!=null)stop.set(true);}).setNegativeButton("Continue",null).show();}else if(galleryMode)showDashboard();else super.onBackPressed();}
    @Override protected void onPause(){super.onPause();if(preview!=null)preview.pause();}
    @Override protected void onDestroy(){closing=true;if(pendingSafetyGrant!=null){store.releaseSafety(pendingSafetyGrant);pendingSafetyGrant=null;}if(stop!=null)stop.set(true);if(preview!=null)preview.dismiss();work.shutdownNow();images.shutdownNow();filterWorker.shutdownNow();thumbs.evictAll();main.removeCallbacksAndMessages(null);super.onDestroy();}
}
