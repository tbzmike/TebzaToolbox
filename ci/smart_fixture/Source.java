package za.co.tebza.smartfixture;
import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.WindowManager;
import android.widget.*;
import android.view.Gravity;
public class Source extends Activity {
 public void onCreate(Bundle b){super.onCreate(b);if(getIntent().getBooleanExtra("secure",false))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  if(getIntent().getBooleanExtra("canvas",false)){
   android.view.View canvas=new android.view.View(this){
    final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    protected void onDraw(android.graphics.Canvas c){c.drawColor(Color.WHITE);paint.setColor(Color.BLACK);paint.setTextSize(34*getResources().getDisplayMetrics().scaledDensity);paint.setTextAlign(android.graphics.Paint.Align.CENTER);c.drawText("TEBZA CANVAS",getWidth()/2f,getHeight()*.56f,paint);}
   };canvas.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);setContentView(canvas);return;
  }
  LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setGravity(Gravity.CENTER);l.setBackgroundColor(Color.WHITE);
  TextView art=new TextView(this);art.setGravity(Gravity.CENTER);art.setBackgroundColor(Color.rgb(227,24,65));art.setText("IMAGE");art.setTextColor(Color.WHITE);art.setTextSize(36);l.addView(art,new LinearLayout.LayoutParams(-1,0,1));
  android.os.Handler h=new android.os.Handler(getMainLooper());h.postDelayed(new Runnable(){boolean alternate;public void run(){if(isFinishing())return;alternate=!alternate;art.setBackgroundColor(alternate?Color.rgb(120,55,225):Color.rgb(227,24,65));h.postDelayed(this,550);}},550);
  TextView label=new TextView(this);label.setText("TEBZA TEST\nSCREEN TEXT");label.setTextColor(Color.BLACK);label.setTextSize(42);label.setGravity(Gravity.CENTER);l.addView(label,new LinearLayout.LayoutParams(-1,0,2));
  if(getIntent().getBooleanExtra("change_text",false))h.postDelayed(()->label.setText("ALTERED SCREEN\nTEXT"),12000);
  TextView art2=new TextView(this);art2.setGravity(Gravity.CENTER);art2.setBackgroundColor(Color.rgb(22,161,104));art2.setText("GREEN");art2.setOnClickListener(v->{android.content.ClipboardManager cb=getSystemService(android.content.ClipboardManager.class);android.content.ClipData data=cb.getPrimaryClip();if(data!=null&&data.getItemCount()>0)art2.setText("CLIP: "+data.getItemAt(0).coerceToText(this));});art2.setTextSize(30);art2.setTextColor(Color.WHITE);l.addView(art2,new LinearLayout.LayoutParams(-1,0,1));setContentView(l);
 }
}
