package za.co.tebza.toolbox;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.util.concurrent.*;

/** Native one-file preview and exact selected-only review pager. */
final class WaMediaPreview {
    private final WhatsAppCleanerActivity host;
    private final List<WaMediaStore.Entry> entries;
    private final boolean review;
    private int index;
    private Dialog dialog;
    private LinearLayout body,header,media,buttons;
    private TextView fileTitle,number,pin,choose,pdfPage;
    private TextView fallback;
    private VideoView video;
    private MediaPlayer audio;
    private SeekBar seek;
    private TextView audioControl,audioPosition;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->new Thread(r,"WhatsApp-preview"));
    private Future<?> task;
    private int page;
    private volatile long generation;
    private volatile boolean closed;
    private final int bg=0xff0f1c16,fg=0xfff2fff7,green=0xff8de7b0;
    private Runnable ticker;
    WaMediaPreview(WhatsAppCleanerActivity host,List<WaMediaStore.Entry> items,int current,boolean review){
        this.host=host;this.entries=new ArrayList<>(items);index=Math.max(0,Math.min(current,items.size()-1));this.review=review;
    }
    private int dp(float x){return host.dp(x);}
    private TextView txt(String s,int size,int color,boolean bold){return host.label(s,size,color,bold);}
    private TextView control(String s,Runnable action){
        TextView v=txt(s,14,fg,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(44));v.setPadding(dp(8),dp(8),dp(8),dp(8));v.setBackground(host.shape(0xff284239,0,12));v.setClickable(true);v.setOnClickListener(w->{if(!closed)action.run();});return v;
    }
    private void weight(LinearLayout row,View v){host.weight(row,v);}
    void show(){
        dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar);dialog.getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE);
        body=host.column();body.setBackgroundColor(bg);body.setPadding(dp(12),dp(10),dp(12),dp(10));body.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(12)+i.getSystemWindowInsetLeft(),dp(10)+i.getSystemWindowInsetTop(),dp(12)+i.getSystemWindowInsetRight(),dp(10)+i.getSystemWindowInsetBottom());return i.consumeSystemWindowInsets();});
        header=host.column();LinearLayout top=host.row();top.addView(control("‹ Close",this::dismiss),new LinearLayout.LayoutParams(dp(90),-2));
        number=txt("",15,green,true);number.setGravity(Gravity.CENTER);top.addView(number,new LinearLayout.LayoutParams(0,-2,1));
        if(review)top.addView(control("Actions",()->{dismiss();host.reviewActions();}),new LinearLayout.LayoutParams(dp(90),-2));
        header.addView(top);fileTitle=txt("",18,fg,true);fileTitle.setMaxLines(2);fileTitle.setPadding(dp(4),dp(7),dp(4),dp(3));header.addView(fileTitle);
        // Swiping over the review count or filename advances only selected files.
        View.OnTouchListener swipe=new View.OnTouchListener(){float startX,startY;public boolean onTouch(View v,MotionEvent e){if(!review)return false;if(e.getAction()==MotionEvent.ACTION_DOWN){startX=e.getX();startY=e.getY();return true;}if(e.getAction()==MotionEvent.ACTION_UP){float x=e.getX()-startX,y=e.getY()-startY;if(Math.abs(x)>dp(48)&&Math.abs(x)>Math.abs(y)*1.5f)step(x<0?1:-1);return true;}return true;}};
        fileTitle.setOnTouchListener(swipe);number.setOnTouchListener(swipe);body.addView(header);
        media=host.column();media.setGravity(Gravity.CENTER);body.addView(media,new LinearLayout.LayoutParams(-1,0,1));
        buttons=host.row();pin=control("Protect",()->{host.previewProtect(current());selectionChanged();});
        choose=control("Select",()->{host.previewToggle(current());selectionChanged();});
        weight(buttons,pin);weight(buttons,choose);weight(buttons,control("Open with…",this::external));body.addView(buttons);
        if(review){LinearLayout paging=host.row();weight(paging,control("‹ Previous",()->step(-1)));weight(paging,control("Next ›",()->step(1)));body.addView(paging);TextView hint=txt("Review only your selected files · swipe the title or use Previous / Next",12,green,false);hint.setGravity(Gravity.CENTER);body.addView(hint);}
        dialog.setContentView(body);dialog.setOnDismissListener(d->shutdown());dialog.show();dialog.getWindow().setLayout(-1,-1);showItem();
    }
    private WaMediaStore.Entry current(){return entries.get(index);}
    private void step(int direction){int next=index+direction;if(next>=0&&next<entries.size()){index=next;showItem();}}
    private void selectionChanged(){if(review&&!host.isSelected(current())){entries.remove(index);if(entries.isEmpty()){dismiss();return;}index=Math.min(index,entries.size()-1);showItem();}else updateToggles();}
    private void updateToggles(){WaMediaStore.Entry e=current();pin.setText(host.isPinned(e)?"🔒 Protected · unpin":"Protect · never delete");choose.setText(host.isSelected(e)?"✓ Selected · untick":"Select");}
    private void showItem(){
        clearMedia();page=0;WaMediaStore.Entry e=current();
        number.setText(review?"Selected "+(index+1)+" / "+entries.size():"File preview");fileTitle.setText(e.name+"\n"+WaMediaStore.bytes(e.size)+" · "+e.account.label);
        updateToggles();long tag=++generation;
        // Never hand any provider file to a decoder before revalidating exact scope.
        fallback=txt("Opening local preview…",15,green,false);fallback.setGravity(Gravity.CENTER);media.addView(fallback,new LinearLayout.LayoutParams(-1,0,1));
        task=worker.submit(()->{
            try{host.mediaStore().live(e,false);if(closed||tag!=generation)return;
                if(WhatsAppCleanerActivity.image(e)){
                    Bitmap bitmap=image(host,e.uri(),2400);
                    if(bitmap==null)throw new IOException("Image format not supported");
                    main.post(()->{if(valid(tag)){media.removeAllViews();PhotoView photo=new PhotoView(host,bitmap,this::step);media.addView(photo,new LinearLayout.LayoutParams(-1,0,1));LinearLayout zoom=host.row();weight(zoom,control("Zoom −",()->photo.zoomBy(.8f)));weight(zoom,control("Zoom +",()->photo.zoomBy(1.25f)));weight(zoom,control("Fit image",photo::fit));media.addView(zoom);}});
                }else if(WhatsAppCleanerActivity.video(e))main.post(()->{if(valid(tag))video(e,tag);});
                else if(WhatsAppCleanerActivity.audio(e))main.post(()->{if(valid(tag))audio(e,tag);});
                else if(e.mime.equals("application/pdf")||e.name.toLowerCase(Locale.ROOT).endsWith(".pdf"))renderPdf(e,0,tag);
                else if(e.mime.startsWith("text/")||e.name.toLowerCase(Locale.ROOT).matches(".*\\.(txt|csv|vcf|json|md)")){
                    String text;try(InputStream in=host.getContentResolver().openInputStream(e.uri());ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        if(in==null)throw new IOException("Cannot open document");byte[] b=new byte[8192];int n;while(out.size()<262144&&(n=in.read(b,0,Math.min(b.length,262144-out.size())))>0)out.write(b,0,n);text=new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8)+(out.size()==262144?"\n\n[Preview limited to 256 KB; Open with to view the entire document]":"");
                    }
                    main.post(()->{if(valid(tag)){media.removeAllViews();ScrollView sc=new ScrollView(host);TextView t=txt(text,15,fg,false);t.setTextIsSelectable(true);t.setPadding(dp(8),dp(8),dp(8),dp(8));sc.addView(t);media.addView(sc,new LinearLayout.LayoutParams(-1,0,1));}});
                }else main.post(()->{if(valid(tag))unavailable("This document format requires an installed viewer. Use Open with for a read-only handoff.");});
            }catch(Exception ex){main.post(()->{if(valid(tag))unavailable("Preview unavailable: "+WaMediaStore.error(ex)+". Use Open with if an installed viewer supports it.");});}
        });
    }
    private boolean valid(long v){return !closed&&generation==v;}
    static Bitmap image(Context c,Uri u,int edge)throws IOException{
        if(Build.VERSION.SDK_INT>=28){
            try{return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),u),(decoder,info,source)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();if(w<=0||h<=0)throw new IllegalArgumentException("Invalid image dimensions");
                float factor=Math.min(1f,(float)edge/Math.max(w,h));decoder.setTargetSize(Math.max(1,(int)(w*factor)),Math.max(1,(int)(h*factor)));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });}catch(ImageDecoder.DecodeException unsupported){/* fallback */}}
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        try(InputStream in=c.getContentResolver().openInputStream(u)){BitmapFactory.decodeStream(in,null,bounds);}
        if(bounds.outWidth<=0||bounds.outHeight<=0)return null;BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=1;
        while(Math.max(bounds.outWidth,bounds.outHeight)/o.inSampleSize>edge*2&&o.inSampleSize<1<<20)o.inSampleSize*=2;
        try(InputStream in=c.getContentResolver().openInputStream(u)){return BitmapFactory.decodeStream(in,null,o);}
    }
    private void unavailable(String s){media.removeAllViews();TextView t=txt(s,15,fg,false);t.setGravity(Gravity.CENTER);t.setPadding(dp(18),dp(18),dp(18),dp(18));media.addView(t,new LinearLayout.LayoutParams(-1,0,1));}
    private void video(WaMediaStore.Entry e,long tag){
        media.removeAllViews();VideoView view=new VideoView(host);video=view;view.setContentDescription("Video preview");
        media.addView(view,new LinearLayout.LayoutParams(-1,0,1));TextView state=txt("Preparing video…",14,green,false);state.setGravity(Gravity.CENTER);media.addView(state);
        LinearLayout controls=host.row();TextView play=control("Play",()->{if(view.isPlaying()){view.pause();state.setText("Paused");}else{view.start();videoTicker(view,state,tag);}});weight(controls,play);weight(controls,control("Restart",()->{view.seekTo(0);view.start();videoTicker(view,state,tag);}));media.addView(controls);
        play.setEnabled(false);
        MediaController controller=new MediaController(host);controller.setAnchorView(view);view.setMediaController(controller);
        view.setOnPreparedListener(p->{if(valid(tag)){state.setText("Video ready · "+duration(p.getDuration()));play.setEnabled(true);}});
        view.setOnCompletionListener(p->{if(valid(tag))state.setText("Video finished");});
        view.setOnErrorListener((p,w,x)->{if(valid(tag))unavailable("Android cannot play this video codec. Use Open with if you have a compatible player.");return true;});
        view.setVideoURI(e.uri());view.requestFocus();
    }
    private void videoTicker(VideoView view,TextView state,long tag){if(ticker!=null)main.removeCallbacks(ticker);ticker=new Runnable(){public void run(){if(!valid(tag)||video!=view)return;try{if(view.isPlaying()){state.setText("Playing video · "+duration(view.getCurrentPosition())+" / "+duration(view.getDuration()));main.postDelayed(this,250);}else state.setText("Paused");}catch(RuntimeException ignored){}}};main.postDelayed(ticker,250);}
    private String duration(long ms){long sec=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60);}
    private void audio(WaMediaStore.Entry e,long tag){
        media.removeAllViews();TextView icon=txt("♫",60,green,true);icon.setGravity(Gravity.CENTER);media.addView(icon,new LinearLayout.LayoutParams(-1,0,1));
        audioPosition=txt("Preparing audio…",15,green,false);audioPosition.setGravity(Gravity.CENTER);media.addView(audioPosition);
        seek=new SeekBar(host);seek.setEnabled(false);media.addView(seek);
        audioControl=control("Play",()->{try{if(audio==null)return;if(audio.isPlaying()){audio.pause();audioControl.setText("Play");}else{audio.start();audioControl.setText("Pause");scheduleTicker(tag);}}catch(RuntimeException ignored){}});
        audioControl.setEnabled(false);media.addView(audioControl);
        try{
            MediaPlayer p=new MediaPlayer();audio=p;
            p.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build());
            p.setOnPreparedListener(player->{if(!valid(tag))return;seek.setMax(Math.max(1,p.getDuration()));seek.setEnabled(true);audioControl.setEnabled(true);audioPosition.setText("Audio ready · "+duration(p.getDuration()));});
            p.setOnCompletionListener(player->{if(valid(tag)){audioControl.setText("Play");audioPosition.setText("Playback finished");seek.setProgress(0);}});
            p.setOnErrorListener((player,what,extra)->{if(valid(tag))unavailable("Android cannot play this audio/voice-note codec. Use Open with for a compatible player.");return true;});
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int value,boolean user){if(user&&audio==p)try{p.seekTo(value);}catch(RuntimeException ignored){}}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
            p.setDataSource(host,e.uri());p.prepareAsync();
        }catch(Exception ex){unavailable("Audio unavailable: "+WaMediaStore.error(ex));}
    }
    private void scheduleTicker(long tag){if(ticker!=null)main.removeCallbacks(ticker);ticker=new Runnable(){public void run(){if(!valid(tag)||audio==null)return;try{seek.setProgress(audio.getCurrentPosition());audioPosition.setText("Playing "+duration(audio.getCurrentPosition())+" / "+duration(audio.getDuration()));if(audio.isPlaying())main.postDelayed(this,500);}catch(RuntimeException ignored){}}};main.post(ticker);}
    private void renderPdf(WaMediaStore.Entry e,int requested,long tag){
        try(android.os.ParcelFileDescriptor fd=host.getContentResolver().openFileDescriptor(e.uri(),"r");PdfRenderer renderer=new PdfRenderer(fd)){
            int count=renderer.getPageCount(),p=Math.max(0,Math.min(requested,count-1));Bitmap bitmap;
            try(PdfRenderer.Page sheet=renderer.openPage(p)){float scale=Math.min(2f,1600f/Math.max(sheet.getWidth(),sheet.getHeight()));bitmap=Bitmap.createBitmap(Math.max(1,(int)(sheet.getWidth()*scale)),Math.max(1,(int)(sheet.getHeight()*scale)),Bitmap.Config.ARGB_8888);bitmap.eraseColor(Color.WHITE);sheet.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);}
            main.post(()->{if(!valid(tag))return;page=p;media.removeAllViews();PhotoView photo=new PhotoView(host,bitmap,this::step);media.addView(photo,new LinearLayout.LayoutParams(-1,0,1));
                pdfPage=txt("PDF page "+(p+1)+" / "+count,14,green,true);pdfPage.setGravity(Gravity.CENTER);media.addView(pdfPage);LinearLayout row=host.row();
                weight(row,control("Previous page",()->pdf(e,p-1,count)));weight(row,control("Next page",()->pdf(e,p+1,count)));media.addView(row);});
        }catch(Exception ex){main.post(()->{if(valid(tag))unavailable("PDF preview unavailable: "+WaMediaStore.error(ex)+". Try Open with.");});}
    }
    private void pdf(WaMediaStore.Entry e,int next,int count){if(next<0||next>=count)return;long tag=++generation;if(task!=null)task.cancel(true);task=worker.submit(()->renderPdf(e,next,tag));}
    private void external(){
        WaMediaStore.Entry e=current();try{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(e.uri(),e.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("Selected media file",e.uri()));host.startActivity(Intent.createChooser(i,"Open this file with…"));
        }catch(RuntimeException ex){host.toast("No compatible viewer found");}
    }
    void pause(){try{if(video!=null&&video.isPlaying())video.pause();if(audio!=null&&audio.isPlaying()){audio.pause();if(audioControl!=null)audioControl.setText("Play");}}catch(RuntimeException ignored){}}
    private void clearMedia(){if(task!=null){task.cancel(true);task=null;}if(ticker!=null){main.removeCallbacks(ticker);ticker=null;}if(video!=null){video.stopPlayback();video=null;}if(audio!=null){try{audio.release();}catch(RuntimeException ignored){}audio=null;}}
    void dismiss(){if(dialog!=null&&dialog.isShowing())dialog.dismiss();else shutdown();}
    private void shutdown(){if(closed)return;closed=true;++generation;clearMedia();worker.shutdownNow();main.removeCallbacksAndMessages(null);}
    /** Bounded decoded image, pinch/drag/double-tap; zoomed gestures never page. */
    private final class PhotoView extends View {
        final Bitmap bitmap;final java.util.function.IntConsumer swipe;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);final ScaleGestureDetector scaleDetector;
        final GestureDetector gestures;float zoom=1,tx=0,ty=0,lastX,lastY,downX,downY;boolean scaled;
        PhotoView(Context c,Bitmap b,java.util.function.IntConsumer swipe){super(c);bitmap=b;this.swipe=swipe;setContentDescription("Photo preview · pinch or zoom controls");setBackgroundColor(Color.BLACK);
            scaleDetector=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){public boolean onScale(ScaleGestureDetector d){scaled=true;zoomBy(d.getScaleFactor());return true;}});
            gestures=new GestureDetector(c,new GestureDetector.SimpleOnGestureListener(){public boolean onDown(MotionEvent e){return true;}public boolean onDoubleTap(MotionEvent e){if(zoom>1)fit();else zoomBy(2);scaled=true;return true;}});
        }
        void zoomBy(float ratio){zoom=Math.max(1,Math.min(6,zoom*ratio));if(zoom<=1){tx=ty=0;}clamp();setContentDescription(String.format(Locale.ROOT,"Photo preview · %.1fx zoom",zoom));invalidate();}
        void fit(){zoom=1;tx=ty=0;setContentDescription("Photo preview · 1.0x zoom");invalidate();}
        private float base(){return Math.min((float)getWidth()/bitmap.getWidth(),(float)getHeight()/bitmap.getHeight());}
        private void clamp(){float b=base()*zoom;float maxX=Math.max(0,(bitmap.getWidth()*b-getWidth())/2),maxY=Math.max(0,(bitmap.getHeight()*b-getHeight())/2);tx=Math.max(-maxX,Math.min(maxX,tx));ty=Math.max(-maxY,Math.min(maxY,ty));}
        @Override protected void onDraw(Canvas c){if(getWidth()==0||getHeight()==0)return;float s=base()*zoom;float x=(getWidth()-bitmap.getWidth()*s)/2+tx,y=(getHeight()-bitmap.getHeight()*s)/2+ty;c.drawBitmap(bitmap,null,new RectF(x,y,x+bitmap.getWidth()*s,y+bitmap.getHeight()*s),paint);}
        @Override public boolean onTouchEvent(MotionEvent e){
            scaleDetector.onTouchEvent(e);gestures.onTouchEvent(e);
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:lastX=downX=e.getX();lastY=downY=e.getY();scaled=false;return true;
                case MotionEvent.ACTION_POINTER_DOWN:scaled=true;return true;
                case MotionEvent.ACTION_MOVE:if(zoom>1&&!scaleDetector.isInProgress()&&e.getPointerCount()==1){tx+=e.getX()-lastX;ty+=e.getY()-lastY;clamp();invalidate();}lastX=e.getX();lastY=e.getY();return true;
                case MotionEvent.ACTION_UP:float dx=e.getX()-downX,dy=e.getY()-downY;if(review&&!scaled&&zoom<=1&&Math.abs(dx)>dp(60)&&Math.abs(dx)>Math.abs(dy)*1.5f)swipe.accept(dx<0?1:-1);return true;
                default:return true;
            }
        }
    }
}
