package za.co.tebza.toolbox;

/** Pixel geometry independent of the view scale, tested without Android. */
final class SmartSelectGeometry {
 static int clamp(int n,int lo,int hi){return Math.max(lo,Math.min(hi,n));}
 static int[] box(float x0,float y0,float x1,float y1,float left,float top,float scale,int w,int h) {
  if(!(scale>0)||w<=0||h<=0)throw new IllegalArgumentException("Invalid image");
  int x=clamp((int)Math.floor((Math.min(x0,x1)-left)/scale),0,w-1);
  int y=clamp((int)Math.floor((Math.min(y0,y1)-top)/scale),0,h-1);
  int endX=clamp((int)Math.ceil((Math.max(x0,x1)-left)/scale),x+1,w);
  int endY=clamp((int)Math.ceil((Math.max(y0,y1)-top)/scale),y+1,h);
  return new int[]{x,y,endX-x,endY-y};
 }
}
