package za.co.tebza.toolbox;

import android.graphics.*;
import java.util.*;

/** Ephemeral native character geometry. No OCR, disk, events or result screen. */
final class LiveTextIndex {
 static final class Unit {
  final String value; final RectF bounds; final int run; final boolean whole;
  Unit(String s,RectF r,int group,boolean full){value=s;bounds=new RectF(r);run=group;whole=full;}
 }
 final List<Unit> units;
 int start=-1,end=-1;
 LiveTextIndex(List<Unit> text){units=text;}
 boolean hasSelection(){return start>=0&&end>=start&&end<units.size();}
 boolean hasWords(){for(Unit u:units)if(!u.whole)return true;return false;}
 int near(float x,float y,float maxDistance){
  int best=-1;float dist=maxDistance*maxDistance;
  for(int i=0;i<units.size();i++){Unit u=units.get(i);RectF r=u.bounds;if(r.isEmpty())continue;
   float dx=Math.max(0,Math.max(r.left-x,x-r.right)),dy=Math.max(0,Math.max(r.top-y,y-r.bottom));
   float d=dx*dx+dy*dy;if(d<dist||best<0&&d==dist){dist=d;best=i;}
  }return best;
 }
 private boolean space(int i){String v=units.get(i).value;return v.trim().isEmpty();}
 void word(int chosen){
  if(chosen<0||chosen>=units.size())return;
  Unit u=units.get(chosen);start=end=chosen;
  if(u.whole)return;
  if(space(chosen)){if(chosen+1<units.size()&&units.get(chosen+1).run==u.run&&!space(chosen+1))chosen++;else if(chosen>0&&units.get(chosen-1).run==u.run&&!space(chosen-1))chosen--;else return;}
  start=end=chosen;
  while(start>0&&units.get(start-1).run==u.run&&!space(start-1))start--;
  while(end+1<units.size()&&units.get(end+1).run==u.run&&!space(end+1))end++;
 }
 void range(int fixed,int chosen){if(fixed>=0&&chosen>=0&&fixed<units.size()&&chosen<units.size()){start=Math.min(fixed,chosen);end=Math.max(fixed,chosen);}}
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
