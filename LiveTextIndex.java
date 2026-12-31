package za.co.tebza.toolbox;

import android.graphics.*;
import java.util.*;

/** Ephemeral native character geometry. No OCR, disk, events or result screen. */
final class LiveTextIndex {
 static final class Unit {
  final String value; final RectF bounds; final int run; final boolean whole; long pixels;
  Unit(String s,RectF r,int group,boolean full){value=s;bounds=new RectF(r);run=group;whole=full;}
 }
 final List<Unit> units;
 final List<RectF> coarse; final boolean optical;
 int start=-1,end=-1;
 LiveTextIndex(List<Unit> text){this(text,Collections.emptyList(),false);}
 LiveTextIndex(List<Unit> text,List<RectF> imprecise,boolean ocr){units=text;coarse=imprecise;optical=ocr;}
 boolean coarseAt(float x,float y){for(RectF b:coarse)if(b.contains(x,y))return true;return false;}
 boolean hasSelection(){return start>=0&&end>=start&&end<units.size();}
 boolean hasWords(){for(Unit u:units)if(!u.whole)return true;return false;}
 int near(float x,float y,float maxDistance){
  int best=-1;float dist=maxDistance*maxDistance;
  for(int i=0;i<units.size();i++){Unit u=units.get(i);RectF r=u.bounds;if(r.isEmpty())continue;
   float dx=Math.max(0,Math.max(r.left-x,x-r.right)),dy=Math.max(0,Math.max(r.top-y,y-r.bottom));
   float d=dx*dx+dy*dy;if(d<dist||best<0&&d==dist||best>=0&&d==dist&&Math.abs(x-r.centerX())<Math.abs(x-units.get(best).bounds.centerX())){dist=d;best=i;}
  }return best;
 }
 private boolean space(int i){String v=units.get(i).value;return v.trim().isEmpty();}
 // TextView/Chromium can return a node-sized rectangle for every letter.
 // Reject repeated or substantially overlapping *distinct graphemes*.
 static boolean precise(List<Unit> units){
  java.util.HashSet<String> seen=new java.util.HashSet<>(); RectF previous=null; int count=0;
  for(Unit u:units){RectF r=u.bounds;if(u.value.trim().isEmpty()||r.isEmpty())continue;
   if(!Float.isFinite(r.left)||!Float.isFinite(r.top)||!Float.isFinite(r.right)||!Float.isFinite(r.bottom))return false;
   if(!seen.add(Math.round(r.left)+":"+Math.round(r.top)+":"+Math.round(r.right)+":"+Math.round(r.bottom)))return false;
   if(previous!=null){float overlap=Math.max(0,Math.min(r.right,previous.right)-Math.max(r.left,previous.left))*Math.max(0,Math.min(r.bottom,previous.bottom)-Math.max(r.top,previous.top));float small=Math.min(r.width()*r.height(),previous.width()*previous.height());if(small>0&&overlap/small>.88f)return false;}
   previous=r;count++;
  }return count>0;
 }
 static long fingerprint(Bitmap b,RectF screen,Rect window){
  int l=Math.max(0,(int)Math.floor(screen.left-window.left)),t=Math.max(0,(int)Math.floor(screen.top-window.top));
  int r=Math.min(b.getWidth(),(int)Math.ceil(screen.right-window.left)),d=Math.min(b.getHeight(),(int)Math.ceil(screen.bottom-window.top));
  if(r<=l||d<=t)return 0;long hash=0xcbf29ce484222325L;int[] row=new int[r-l];
  for(int y=t;y<d;y++){b.getPixels(row,0,row.length,l,y,row.length,1);for(int px:row){hash^=px;hash*=0x100000001b3L;}}return hash==0?1:hash;
 }
 boolean pixelsMatch(Bitmap b,Rect window){if(!optical||!hasSelection())return false;for(int i=start;i<=end;i++){Unit u=units.get(i);if(!u.bounds.isEmpty()&&(u.pixels==0||fingerprint(b,u.bounds,window)!=u.pixels))return false;}return true;}
 void word(int chosen){
  if(chosen<0||chosen>=units.size())return;
  Unit u=units.get(chosen);start=end=chosen;
  if(u.whole)return;
  if(space(chosen)){if(chosen+1<units.size()&&units.get(chosen+1).run==u.run&&!space(chosen+1))chosen++;else if(chosen>0&&units.get(chosen-1).run==u.run&&!space(chosen-1))chosen--;else {start=end=-1;return;}}
  start=end=chosen;
  while(start>0&&units.get(start-1).run==u.run&&!space(start-1))start--;
  while(end+1<units.size()&&units.get(end+1).run==u.run&&!space(end+1))end++;
 }
 void range(int fixed,int chosen){if(fixed>=0&&chosen>=0&&fixed<units.size()&&chosen<units.size()){int a=Math.min(fixed,chosen),b=Math.max(fixed,chosen);while(a<b&&units.get(a).bounds.isEmpty())a++;while(b>a&&units.get(b).bounds.isEmpty())b--;if(!units.get(a).bounds.isEmpty()&&!units.get(b).bounds.isEmpty()){start=a;end=b;}}}
 float handleX(boolean beginning){int at=beginning?start:end;RectF b=units.get(at).bounds;boolean rtl=false;for(int j=at+1;j<units.size()&&units.get(j).run==units.get(at).run;j++){RectF next=units.get(j).bounds;if(next.isEmpty())continue;if(Math.abs(next.centerY()-b.centerY())<Math.max(next.height(),b.height())*.5f)rtl=next.centerX()<b.centerX();break;}if(!rtl&&at>0){RectF prior=units.get(at-1).bounds;if(!prior.isEmpty()&&units.get(at-1).run==units.get(at).run&&Math.abs(prior.centerY()-b.centerY())<Math.max(prior.height(),b.height())*.5f)rtl=prior.centerX()>b.centerX();}return (beginning!=rtl)?b.left:b.right;}
 RectF startRect(){return hasSelection()?units.get(start).bounds:null;}
 RectF endRect(){return hasSelection()?units.get(end).bounds:null;}
 RectF selectionBounds(){RectF box=new RectF();if(hasSelection())for(int i=start;i<=end;i++)if(!units.get(i).bounds.isEmpty())box.union(units.get(i).bounds);return box;}
 boolean selectionMatches(LiveTextIndex fresh){
  if(!hasSelection()||fresh==null)return false;
  int size=end-start+1;
  // Compare only selected characters, adjacent separators, and screen
  // geometry; unrelated animated widgets don't invalidate this selection.
  for(int first=0;first+size<=fresh.units.size();first++){
   Unit a=units.get(start),b=fresh.units.get(first);
   if(!sameUnit(a,b))continue;boolean equal=true;
   for(int j=1;j<size;j++)if(!sameUnit(units.get(start+j),fresh.units.get(first+j))){equal=false;break;}
   if(equal)return true;
  }
  return false;
 }
 private static boolean sameUnit(Unit a,Unit b){
  if(a.whole!=b.whole||!a.value.equals(b.value))return false;
  if(a.bounds.isEmpty()||b.bounds.isEmpty())return a.bounds.isEmpty()&&b.bounds.isEmpty();
  return Math.abs(a.bounds.left-b.bounds.left)<=2&&Math.abs(a.bounds.top-b.bounds.top)<=2&&Math.abs(a.bounds.right-b.bounds.right)<=2&&Math.abs(a.bounds.bottom-b.bounds.bottom)<=2;
 }
 String selected(){
  if(!hasSelection())return "";
  StringBuilder out=new StringBuilder();int prior=-1;
  for(int i=start;i<=end;i++){Unit u=units.get(i);if(prior>=0&&u.run!=prior)out.append('\n');out.append(u.value);prior=u.run;}
  return out.toString().trim();
 }
}
