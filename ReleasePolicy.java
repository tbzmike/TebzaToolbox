package za.co.tebza.toolbox;

/** Strict stable-release comparison, independent of networking or Android UI. */
final class ReleasePolicy {
 static String stableVersion(String value){
  if(value==null)return null;
  String v=value.startsWith("v")?value.substring(1):value;
  return v.matches("(?:0|[1-9][0-9]{0,8})\\.(?:0|[1-9][0-9]{0,8})\\.(?:0|[1-9][0-9]{0,8})")?v:null;
 }
 static int compare(String a,String b){
  String x=stableVersion(a),y=stableVersion(b);
  if(x==null||y==null)throw new IllegalArgumentException("Invalid stable version");
  String[] xs=x.split("\\."),ys=y.split("\\.");
  for(int i=0;i<3;i++){int n=Integer.compare(Integer.parseInt(xs[i]),Integer.parseInt(ys[i]));if(n!=0)return n;}
  return 0;
 }
 static String stableRelease(String tag,boolean draft,boolean prerelease,boolean apkAvailable){
  return draft||prerelease||!apkAvailable?null:stableVersion(tag);
 }
 static boolean isNewer(String installed,String latest){
  return stableVersion(installed)!=null&&stableVersion(latest)!=null&&compare(latest,installed)>0;
 }
 static boolean shouldNotify(String installed,String latest,String last,boolean enabled,boolean permission){
  return enabled&&permission&&isNewer(installed,latest)&&(stableVersion(last)==null||compare(latest,last)>0);
 }
}
