package za.co.tebza.toolbox;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;
/** One official stable release and one exact named APK. No arbitrary URLs. */
final class ReleaseMetadata {
 static final long MAX_SIZE=128L*1024*1024;
 static final class Asset {
  final String version,url,digest; final long size;
  Asset(String v,String u,long s,String d){version=v;url=u;size=s;digest=d;}
  String json(){try{return new JSONObject().put("version",version).put("url",url).put("size",size).put("digest",digest).toString();}catch(Exception e){throw new IllegalStateException(e);}}
  static Asset restore(String encoded)throws Exception{
   JSONObject o=new JSONObject(encoded);
   String v=o.getString("version"),u=o.getString("url"),d=o.getString("digest");
   long s=o.getLong("size");
   if(!v.equals(ReleasePolicy.stableVersion(v))||!official(v).equals(u)||s<=0||s>MAX_SIZE||(!d.isEmpty()&&!d.matches("[a-f0-9]{64}")))throw new IOException("Invalid update metadata");
   return new Asset(v,u,s,d);
  }
 }
 static String official(String v){return "https://github.com/tbzmike/TebzaToolbox/releases/download/v"+v+"/TebzaToolbox-"+v+".apk";}
 static Asset asset(String json)throws Exception{
  JSONObject o=new JSONObject(json);String tag=o.getString("tag_name"),v=ReleasePolicy.stableVersion(tag);
  if(v==null||!tag.equals("v"+v)||o.getBoolean("draft")||o.getBoolean("prerelease"))throw new IOException("Not an official stable release");
  Asset found=null;JSONArray assets=o.getJSONArray("assets");
  for(int i=0;i<assets.length();i++){
   JSONObject a=assets.getJSONObject(i);String name="TebzaToolbox-"+v+".apk";
   if(!name.equals(a.optString("name")))continue;
   long size=a.optLong("size",0);String url=a.optString("browser_download_url"),d=a.optString("digest","");
   if(a.isNull("digest"))d="";
   if(found!=null||size<=0||size>MAX_SIZE||!official(v).equals(url)||(!d.isEmpty()&&!d.matches("sha256:[a-fA-F0-9]{64}")))throw new IOException("Invalid release asset");
   found=new Asset(v,url,size,d.isEmpty()?"":d.substring(7).toLowerCase(java.util.Locale.ROOT));
  }
  if(found==null)throw new IOException("No verified APK metadata");return found;
 }
 static String parse(String json)throws Exception{return asset(json).version;}
}
