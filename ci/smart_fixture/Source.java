package za.co.tebza.smartfixture;
import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.WindowManager;
import android.widget.*;
import android.view.Gravity;
public class Source extends Activity {
 public void onCreate(Bundle b){super.onCreate(b);if(getIntent().getBooleanExtra("secure",false))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  if(getIntent().getBooleanExtra("clipboard_only",false)){
   TextView clipboard=new TextView(this);clipboard.setTextSize(24);clipboard.setGravity(Gravity.CENTER);clipboard.setTextColor(Color.BLACK);clipboard.setBackgroundColor(Color.WHITE);
   clipboard.setText("Read test clipboard");clipboard.setOnClickListener(v->{android.content.ClipData data=getSystemService(android.content.ClipboardManager.class).getPrimaryClip();if(data!=null&&data.getItemCount()>0)clipboard.setText("CLIP: "+data.getItemAt(0).coerceToText(this));});setContentView(clipboard);return;
  }
  if(getIntent().getBooleanExtra("canvas",false)){
   android.view.View canvas=new android.view.View(this){
    final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    protected void onDraw(android.graphics.Canvas c){c.drawColor(Color.WHITE);paint.setColor(Color.BLACK);paint.setTextSize(34*getResources().getDisplayMetrics().scaledDensity);paint.setTextAlign(android.graphics.Paint.Align.CENTER);c.drawText("TEBZA CANVAS",getWidth()/2f,getHeight()*.56f,paint);}
   };canvas.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);setContentView(canvas);return;
  }
  LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setGravity(Gravity.CENTER);l.setBackgroundColor(Color.WHITE);
  TextView art=new TextView(this);art.setGravity(Gravity.CENTER);art.setBackgroundColor(Color.rgb(227,24,65));art.setText("IMAGE");art.setTextColor(Color.WHITE);art.setTextSize(36);l.addView(art,new LinearLayout.LayoutParams(-1,0,1));
  android.os.Handler h=new android.os.Handler(getMainLooper());h.postDelayed(new Runnable(){boolean alternate;public void run(){if(isFinishing())return;alternate=!alternate;art.setBackgroundColor(alternate?Color.rgb(120,55,225):Color.rgb(227,24,65));h.postDelayed(this,550);}},550);
  TextView label=getIntent().getBooleanExtra("coarse",false)?new TextView(this){
   @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info){
    super.onInitializeAccessibilityNodeInfo(info);info.setAvailableExtraData(java.util.Collections.singletonList(android.view.accessibility.AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY));
   }
   @Override public void addExtraDataToAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info,String key,Bundle args){
    if(!android.view.accessibility.AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY.equals(key)){super.addExtraDataToAccessibilityNodeInfo(info,key,args);return;}
    int n=args.getInt(android.view.accessibility.AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH);
    int[] xy=new int[2];getLocationOnScreen(xy);android.os.Parcelable[] boxes=new android.os.Parcelable[n];
    // Deterministically emulate Chromium/OEM coarse entire-paragraph geometry.
    for(int i=0;i<n;i++)boxes[i]=new android.graphics.RectF(xy[0],xy[1],xy[0]+getWidth(),xy[1]+getHeight());
    info.getExtras().putParcelableArray(key,boxes);
   }
  }:new TextView(this);label.setText("TEBZA TEST\nSCREEN TEXT");label.setTextColor(Color.BLACK);label.setTextSize(42);label.setGravity(Gravity.CENTER);if(getIntent().getBooleanExtra("web",false)){
   android.webkit.WebView web=new android.webkit.WebView(this);web.setBackgroundColor(Color.WHITE);
   web.loadDataWithBaseURL(null,"<html><head><meta name='viewport' content='width=device-width, initial-scale=1'><style>html,body{margin:0;background:white;color:black;height:100%;font:42px sans-serif}body{display:flex;align-items:center;justify-content:center;text-align:center}</style></head><body><p>TEBZA TEST<br>SCREEN TEXT</p></body></html>","text/html","UTF-8",null);
   l.addView(web,new LinearLayout.LayoutParams(-1,0,2));
  }else l.addView(label,new LinearLayout.LayoutParams(-1,0,2));
  if(getIntent().getBooleanExtra("change_text",false))h.postDelayed(()->label.setText("ALTERED SCREEN\nTEXT"),getIntent().getIntExtra("change_after",12000));
  TextView art2=new TextView(this);art2.setGravity(Gravity.CENTER);art2.setBackgroundColor(Color.rgb(22,161,104));art2.setText("GREEN");art2.setOnClickListener(v->{android.content.ClipboardManager cb=getSystemService(android.content.ClipboardManager.class);android.content.ClipData data=cb.getPrimaryClip();if(data!=null&&data.getItemCount()>0)art2.setText("CLIP: "+data.getItemAt(0).coerceToText(this));});art2.setTextSize(30);art2.setTextColor(Color.WHITE);l.addView(art2,new LinearLayout.LayoutParams(-1,0,1));setContentView(l);
 }
}
