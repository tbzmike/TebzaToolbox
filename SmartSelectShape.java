package za.co.tebza.toolbox;

import android.graphics.*;

/** A selected live screen path. The bitmap only exists after explicit capture. */
final class SmartSelectShape {
 static final int RECT=0, OVAL=1, LASSO=2;
 final Path path; final RectF bounds=new RectF();
 SmartSelectShape(Path screenPath){path=new Path(screenPath);path.computeBounds(bounds,true);}
 Region region(){Rect outer=new Rect();bounds.roundOut(outer);Region clip=new Region(outer);Region result=new Region();result.setPath(path,clip);return result;}
 Bitmap crop(Bitmap screenshot,Rect targetBounds){
  Rect selected=new Rect();bounds.roundOut(selected);
  if(!selected.intersect(targetBounds)||selected.width()<2||selected.height()<2)throw new IllegalStateException("Draw a region inside the original app.");
  if(screenshot.getWidth()!=targetBounds.width()||screenshot.getHeight()!=targetBounds.height())throw new IllegalStateException("The source display geometry changed. Select again.");
  Bitmap result=Bitmap.createBitmap(selected.width(),selected.height(),Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(result);Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  // Draw image, then DST_IN the exact user path; antialiased alpha edges.
  c.drawBitmap(screenshot,targetBounds.left-selected.left,targetBounds.top-selected.top,fill);
  Bitmap mask=Bitmap.createBitmap(selected.width(),selected.height(),Bitmap.Config.ARGB_8888);
  try{
   Canvas mc=new Canvas(mask);Path p=new Path(path);p.offset(-selected.left,-selected.top);fill.setColor(Color.WHITE);mc.drawPath(p,fill);
   fill.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));c.drawBitmap(mask,0,0,fill);fill.setXfermode(null);
  }finally{mask.recycle();}
  return result;
 }
}
