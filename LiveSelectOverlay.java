package za.co.tebza.toolbox;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Temporary interactive accessibility overlay. No screen image exists during drawing. */
final class LiveSelectOverlay {
 interface TextReady {void ready(LiveTextIndex index,String problem);}
 interface Action { void selected(SmartSelectShape shape,boolean text); void dismissed();
  default void requestLiveText(TextReady callback){callback.ready(null,"Live text unavailable. Draw a region and use offline OCR.");}
  default void endLiveText(){}
  default void requestOpticalText(TextReady callback){callback.ready(null,"Live OCR unavailable.");}
  default void verifyLiveText(LiveTextIndex selection,java.util.function.Consumer<Boolean> ready){ready.accept(false);}
 }
 final Context service; final WindowManager manager; final Action action;
 final FrameLayout root; final Draw canvas; final LinearLayout toolbar, shapes, commands;
 private boolean open,registered; private FrameLayout embedded; private final Handler ui=new Handler(Looper.getMainLooper());
 private final BroadcastReceiver sleep=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){close(true);}};
 private final Runnable expire=()->close(true);
 private final TextView hint;
 private Button rect,oval,lasso;private LiveTextIndex textIndex;private boolean textLoading,ocrFallback,nativePreparing,queuedTextTap; private float queuedX,queuedY;
 LiveSelectOverlay(Context s,Action a){
  service=s;action=a;manager=s.getSystemService(WindowManager.class);
  root=new FrameLayout(s);root.setBackgroundColor(Color.TRANSPARENT);
  canvas=new Draw(s);root.addView(canvas,new FrameLayout.LayoutParams(-1,-1));
  toolbar=new LinearLayout(s);toolbar.setOrientation(1);toolbar.setPadding(dp(6),dp(4),dp(6),dp(4));
  GradientDrawable bg=new GradientDrawable();bg.setColor(0xee172531);bg.setCornerRadius(dp(22));bg.setStroke(dp(1),0xff5ae3d2);toolbar.setBackground(bg);toolbar.setElevation(dp(6));
  hint=new TextView(s);hint.setGravity(Gravity.CENTER);hint.setTextSize(11);hint.setSingleLine(true);hint.setEllipsize(android.text.TextUtils.TruncateAt.END);hint.setTextColor(0xffdcfff9);hint.setText("Draw over the live screen");toolbar.addView(hint,new LinearLayout.LayoutParams(-1,-2));
  shapes=new LinearLayout(s);shapes.setGravity(Gravity.CENTER);
  rect=button(shapes,"▭ Rect","Rectangle selection",()->mode(SmartSelectShape.RECT));oval=button(shapes,"◯ Oval","Oval selection",()->mode(SmartSelectShape.OVAL));lasso=button(shapes,"✎ Lasso","Freehand lasso selection",()->mode(SmartSelectShape.LASSO));
  toolbar.addView(shapes,new LinearLayout.LayoutParams(-1,-2));
  commands=new LinearLayout(s);commands.setGravity(Gravity.CENTER);
  imageCommands();
  toolbar.addView(commands,new LinearLayout.LayoutParams(-1,-2));
  FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);bp.topMargin=dp(38);bp.leftMargin=bp.rightMargin=dp(4);root.addView(toolbar,bp);mode(SmartSelectShape.RECT);
 }
 private int dp(float v){return Math.round(v*service.getResources().getDisplayMetrics().density);}
 private Button button(LinearLayout row,String label,String desc,Runnable act){
  Button b=new Button(service);b.setText(label);b.setContentDescription(desc);b.setTextColor(Color.WHITE);b.setTextSize(12);b.setAllCaps(false);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(38));b.setMinimumHeight(dp(38));b.setPadding(dp(7),0,dp(7),0);
  b.setBackgroundColor(Color.TRANSPARENT);b.setOnClickListener(v->act.run());row.addView(b,new LinearLayout.LayoutParams(-2,dp(38)));return b;
 }
 private void mode(int m){nativePreparing=queuedTextTap=false;if(textIndex!=null||textLoading||ocrFallback){textIndex=null;textLoading=false;action.endLiveText();imageCommands();}ocrFallback=false;canvas.mode=m;canvas.reset();rect.setTextColor(m==0?0xff55ffe0:Color.WHITE);oval.setTextColor(m==1?0xff55ffe0:Color.WHITE);lasso.setTextColor(m==2?0xff55ffe0:Color.WHITE);hint.setText(m==2?"Draw a freehand enclosure":"Drag a region · adjust corner handles");}
 private void imageCommands(){
  commands.removeAllViews();
  Button text=button(commands,"Text","Select live text",this::textMode);
  if(service instanceof SmartSelectService)immediateTextTap(text);
  button(commands,"Image","Capture selected image",()->submit(false));button(commands,"×","Close Smart Select",()->close(true));
 }
 // A View's default touch click may be posted to the main queue after
 // ACTION_UP. A user's immediately following Canvas tap can otherwise be
 // interpreted as image drawing before Text mode is armed. Dispatch this
 // particular UI command synchronously, exactly once for an in-bounds tap.
 // Keyboard/Accessibility activation still uses the same normal performClick.
 private void immediateTextTap(Button b){
  final boolean[] down={false};
  b.setOnTouchListener((view,e)->{
   boolean inside=e.getX()>=0&&e.getX()<view.getWidth()&&e.getY()>=0&&e.getY()<view.getHeight();
   switch(e.getActionMasked()){
    case MotionEvent.ACTION_DOWN:down[0]=inside;view.setPressed(inside);return true;
    case MotionEvent.ACTION_MOVE:if(!inside){down[0]=false;view.setPressed(false);}return true;
    case MotionEvent.ACTION_UP:
     boolean click=down[0]&&inside;down[0]=false;view.setPressed(false);
     if(click)view.performClick();return true;
    case MotionEvent.ACTION_CANCEL:
    case MotionEvent.ACTION_POINTER_DOWN:down[0]=false;view.setPressed(false);return true;
    default:return true;
   }
  });
 }
 private void textMode(){
  if(!open||textLoading)return;
  if(!(service instanceof SmartSelectService)||ocrFallback){submit(true);return;}
  textLoading=nativePreparing=true;queuedTextTap=false;canvas.reset();hint.setText("Checking source text availability…");
  action.requestLiveText((index,problem)->{
   if(!open||!textLoading)return;textLoading=nativePreparing=false;
   if(index==null){queuedTextTap=false;
    ocrFallback=problem==null||!problem.toLowerCase(java.util.Locale.ROOT).contains("protects its screen");
    hint.setContentDescription(problem);hint.setText(ocrFallback?"No live text · draw a region, tap OCR":"Protected screen · text unavailable");
    if(ocrFallback){commands.removeAllViews();button(commands,"OCR","Offline OCR fallback",()->submit(true));button(commands,"Image","Capture selected image",()->submit(false));button(commands,"×","Close Smart Select",()->close(true));}
    return;
   }
   textIndex=index;ocrFallback=false;
   hint.setText(index.hasWords()?"Tap a word · drag text handles":"Tap a word · local live OCR");
   commands.removeAllViews();button(commands,"Copy","Copy selected live text",()->completeText(false));
   button(commands,"Share","Share selected live text",()->completeText(true));
   button(commands,"OCR","Switch to offline OCR region",()->{textIndex=null;action.endLiveText();imageCommands();ocrFallback=true;commands.removeAllViews();button(commands,"OCR","Offline OCR fallback",()->submit(true));button(commands,"Image","Capture selected image",()->submit(false));button(commands,"×","Close Smart Select",()->close(true));canvas.reset();hint.setText("Draw a region, then tap OCR.");});
   button(commands,"×","Close Smart Select",()->close(true));canvas.invalidate();
   if(queuedTextTap){queuedTextTap=false;canvas.chooseWord(queuedX,queuedY);}
  });
 }
 private void opticalMode(float x,float y){
  if(!open||textLoading)return;textLoading=true;canvas.reset();hint.setText("Reading text positions locally (English OCR)…");
  action.requestOpticalText((index,problem)->{
   if(!open||!textLoading)return;textLoading=false;
   if(index==null||index.units.isEmpty()){hint.setText(problem==null?"No precise text positions · use region OCR":problem);return;}
   textIndex=index;int found=index.near(x,y,dp(20));if(found>=0)index.word(found);canvas.updateTextBox();hint.setText(index.hasSelection()?"English OCR · verify highlighted text":"No word at tap · tap visible text again");canvas.invalidate();
  });
 }
 void invalidateLiveText(){
  if(textIndex==null)return;textIndex=null;ocrFallback=false;action.endLiveText();imageCommands();canvas.reset();hint.setText("Source text changed. Tap Text to select the new text.");
 }
 private void completeText(boolean share){
  if(textLoading)return;
  final LiveTextIndex selection=textIndex;
  if(selection==null||!selection.hasSelection()){hint.setText("Tap or drag over exposed source text first.");return;}
  final String value=selection.selected();if(value.isEmpty()){hint.setText("No selected text.");return;}
  textLoading=true;
  action.verifyLiveText(selection,valid->{
   if(!open||textIndex!=selection||!textLoading)return;textLoading=false;
   if(!valid){invalidateLiveText();hint.setText("Text changed · tap Text to select again");return;}
   if(share){
    try{Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,value);
     Intent chooser=Intent.createChooser(send,"Share selected live text").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
     service.startActivity(chooser);close(true);
    }catch(RuntimeException e){hint.setText("No share app available");}
   }else{
    try{service.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Smart Select",value));close(true);Toast.makeText(service,"Selected live text copied",Toast.LENGTH_SHORT).show();}
    catch(RuntimeException e){hint.setText("Android did not allow copying.");}
   }
  });
 }
 void showInActivity(FrameLayout parent){embedded=parent;parent.addView(root,new FrameLayout.LayoutParams(-1,-1));open=true;watch();}
 void show(){
  WindowManager.LayoutParams p=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT);
  p.gravity=Gravity.TOP|Gravity.LEFT;p.setTitle("Smart Select live screen");
  // Protect only our overlay unless the user opted in to result screenshots.
  if(!service.getSharedPreferences("smart_select_settings",Context.MODE_PRIVATE).getBoolean("allow_result_screenshots",false))p.flags|=WindowManager.LayoutParams.FLAG_SECURE;
  if(Build.VERSION.SDK_INT>=28)p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
  manager.addView(root,p);open=true;watch();
 }
 private void watch(){
  if(Build.VERSION.SDK_INT>=33)service.registerReceiver(sleep,new IntentFilter(Intent.ACTION_SCREEN_OFF),Context.RECEIVER_NOT_EXPORTED);else service.registerReceiver(sleep,new IntentFilter(Intent.ACTION_SCREEN_OFF));
  registered=true;ui.postDelayed(expire,120000);
 }
 boolean isOpen(){return open;}
 void close(boolean notify){
  textIndex=null;textLoading=nativePreparing=queuedTextTap=false;
  try{if(open){if(embedded!=null)embedded.removeView(root);else manager.removeViewImmediate(root);}}catch(RuntimeException ignored){}finally{open=false;}
  ui.removeCallbacksAndMessages(null);
  if(registered){registered=false;try{service.unregisterReceiver(sleep);}catch(RuntimeException ignored){}}
  if(notify)action.dismissed();
 }
 private void submit(boolean text){
  if(!open)return;
  if(canvas.path.isEmpty()||canvas.box.width()<dp(5)||canvas.box.height()<dp(5)){hint.setText("Draw a region first");return;}
  Path screen=new Path(canvas.path);int[] loc=new int[2];canvas.getLocationOnScreen(loc);screen.offset(loc[0],loc[1]);SmartSelectShape shape=new SmartSelectShape(screen);
  close(false);action.selected(shape,text);
 }
 private void positionToolbar(){
  // Float away from the selected content; allow access to the whole display.
  FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)toolbar.getLayoutParams();
  boolean top=textIndex!=null?canvas.box.centerY()>dp(145):canvas.box.centerY()>canvas.getHeight()*.5f;
  int next=(top?Gravity.TOP:Gravity.BOTTOM)|Gravity.CENTER_HORIZONTAL;
  if(lp.gravity!=next){lp.gravity=next;lp.topMargin=lp.bottomMargin=dp(38);toolbar.setLayoutParams(lp);}
 }
 private final class Draw extends View{
  final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final Path path=new Path();
  final RectF box=new RectF();int mode,lastDrag=-1,textAnchor=-1;float x0,y0,lastX,lastY,textDownX,textDownY;boolean done,textDragging;
  Draw(Context c){super(c);setContentDescription("Live screen region selector. Draw a rectangle, oval or freehand lasso. Drag inside to move; use corner handles to resize.");setFocusable(true);}
  void reset(){path.reset();box.setEmpty();done=false;invalidate();}
  private void buildRect(float x,float y){box.set(Math.min(x0,x),Math.min(y0,y),Math.max(x0,x),Math.max(y0,y));shape();}
  private void shape(){path.reset();if(mode==SmartSelectShape.OVAL)path.addOval(box,Path.Direction.CW);else path.addRect(box,Path.Direction.CW);}
  private boolean near(float x,float y,float bx,float by){return Math.abs(x-bx)<dp(22)&&Math.abs(y-by)<dp(22);}
  @Override protected void onDraw(Canvas c){
   if(textIndex!=null){
    if(!textIndex.hasSelection())return;
    int[] loc=new int[2];getLocationOnScreen(loc);c.save();c.translate(-loc[0],-loc[1]);
    paint.setStyle(Paint.Style.FILL);paint.setColor(0x5542dec8);
    // Render the geometric union exactly once. Overlapping glyphs cannot accumulate opacity.
    Path highlighted=new Path();for(int i=textIndex.start;i<=textIndex.end;i++){RectF r=textIndex.units.get(i).bounds;if(!r.isEmpty())highlighted.addRect(r,Path.Direction.CW);}c.drawPath(highlighted,paint);
    RectF a=textIndex.startRect(),b=textIndex.endRect();
    paint.setColor(0xff087e82);c.drawCircle(textIndex.handleX(true),a.bottom+dp(5),dp(8),paint);c.drawCircle(textIndex.handleX(false),b.bottom+dp(5),dp(8),paint);
    paint.setColor(Color.WHITE);c.drawCircle(textIndex.handleX(true),a.bottom+dp(5),dp(3),paint);c.drawCircle(textIndex.handleX(false),b.bottom+dp(5),dp(3),paint);
    c.restore();return;
   }
   if(path.isEmpty())return;
   c.save();c.clipOutPath(path);c.drawColor(0x80000000);c.restore();
   paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff50ffe1);paint.setStrokeWidth(dp(2));c.drawPath(path,paint);
   if(done){paint.setStyle(Paint.Style.FILL);for(float x:new float[]{box.left,box.right})for(float y:new float[]{box.top,box.bottom}){paint.setColor(Color.WHITE);c.drawCircle(x,y,dp(6),paint);paint.setColor(0xff0b827e);c.drawCircle(x,y,dp(3),paint);}}
  }
  private boolean textTouch(MotionEvent e){
   int[] loc=new int[2];getLocationOnScreen(loc);float x=e.getX()+loc[0],y=e.getY()+loc[1];
   int near=textIndex.near(x,y,dp(35));
   switch(e.getActionMasked()){
    case MotionEvent.ACTION_DOWN:
     RectF a=textIndex.startRect(),b=textIndex.endRect();textAnchor=-1;textDownX=x;textDownY=y;textDragging=false;
     float ad=a==null?Float.POSITIVE_INFINITY:(float)Math.hypot(x-textIndex.handleX(true),y-(a.bottom+dp(5)));
     float bd=b==null?Float.POSITIVE_INFINITY:(float)Math.hypot(x-textIndex.handleX(false),y-(b.bottom+dp(5)));
     // Choose the nearer handle if both touch targets overlap (single letter).
     if(ad<=dp(25)&&ad<=bd){textAnchor=textIndex.end;textDragging=true;}
     else if(bd<=dp(25)){textAnchor=textIndex.start;textDragging=true;}
     else if(!textIndex.optical&&(near<0||textIndex.coarseAt(x,y)&&!textIndex.units.get(near).bounds.contains(x,y))){opticalMode(x,y);return true;}
     else if(near>=0){textIndex.word(near);textAnchor=textIndex.start;}
     updateTextBox();return true;
    case MotionEvent.ACTION_MOVE:
     if(!textDragging&&(Math.abs(x-textDownX)>dp(6)||Math.abs(y-textDownY)>dp(6)))textDragging=true;
     if(textDragging&&textAnchor>=0&&near>=0){textIndex.range(textAnchor,near);updateTextBox();}return true;
    case MotionEvent.ACTION_UP:textAnchor=-1;updateTextBox();performClick();return true;
    case MotionEvent.ACTION_CANCEL:textAnchor=-1;return true;
   }return true;
  }
  private void chooseWord(float x,float y){
   if(textIndex==null)return;int near=textIndex.near(x,y,dp(35));
   if(!textIndex.optical&&(near<0||textIndex.coarseAt(x,y)&&!textIndex.units.get(near).bounds.contains(x,y)))opticalMode(x,y);
   else if(near>=0){textIndex.word(near);updateTextBox();}
   else hint.setText("No word at tap · tap visible text again");
  }
  private void updateTextBox(){
   if(textIndex!=null&&textIndex.hasSelection()){box.set(textIndex.selectionBounds());int[] loc=new int[2];getLocationOnScreen(loc);box.offset(-loc[0],-loc[1]);positionToolbar();hint.setText(textIndex.optical?"English OCR · drag handles or Copy":"Live text selected · drag handles or Copy");}invalidate();
  }
  @Override public boolean onTouchEvent(MotionEvent e){
   if(textLoading){
    // A fast tap while the explicitly requested secure/native text check is
    // finishing must not silently vanish. Keep exactly one user tap, not a gesture stream.
    if(nativePreparing&&e.getActionMasked()==MotionEvent.ACTION_DOWN){int[] loc=new int[2];getLocationOnScreen(loc);queuedX=e.getX()+loc[0];queuedY=e.getY()+loc[1];queuedTextTap=true;}
    return true;
   }
   if(textIndex!=null)return textTouch(e);
   float x=Math.max(0,Math.min(getWidth(),e.getX())),y=Math.max(0,Math.min(getHeight(),e.getY()));
   switch(e.getActionMasked()){
    case MotionEvent.ACTION_DOWN:
     lastDrag=-1;if(done){if(near(x,y,box.left,box.top))lastDrag=1;else if(near(x,y,box.right,box.top))lastDrag=2;else if(near(x,y,box.left,box.bottom))lastDrag=3;else if(near(x,y,box.right,box.bottom))lastDrag=4;else if(box.contains(x,y))lastDrag=5;}
     if(lastDrag<0){done=false;lastDrag=0;x0=x;y0=y;path.reset();box.set(x,y,x,y);if(mode==SmartSelectShape.LASSO)path.moveTo(x,y);}
     lastX=x;lastY=y;return true;
    case MotionEvent.ACTION_MOVE:
     if(lastDrag==0){if(mode==SmartSelectShape.LASSO){path.lineTo(x,y);path.computeBounds(box,true);}else buildRect(x,y);}
     else if(lastDrag==5){float dx=Math.max(-box.left,Math.min(getWidth()-box.right,x-lastX)),dy=Math.max(-box.top,Math.min(getHeight()-box.bottom,y-lastY));path.offset(dx,dy);box.offset(dx,dy);}
     else if(lastDrag>0){
      RectF old=new RectF(box),next=new RectF(box);float min=dp(8);
      if(lastDrag==1||lastDrag==3)next.left=Math.min(x,next.right-min);else next.right=Math.max(x,next.left+min);
      if(lastDrag==1||lastDrag==2)next.top=Math.min(y,next.bottom-min);else next.bottom=Math.max(y,next.top+min);
      Matrix m=new Matrix();m.setRectToRect(old,next,Matrix.ScaleToFit.FILL);path.transform(m);box.set(next);
     }
     lastX=x;lastY=y;invalidate();return true;
    case MotionEvent.ACTION_UP:
     if(lastDrag==0&&mode==SmartSelectShape.LASSO){path.lineTo(x,y);path.close();path.computeBounds(box,true);}
     if(box.width()<dp(5)||box.height()<dp(5)){reset();return true;}
     done=true;positionToolbar();invalidate();performClick();return true;
    case MotionEvent.ACTION_CANCEL:return true;
   }return true;
  }
  @Override public boolean performClick(){super.performClick();return true;}
 }
}
