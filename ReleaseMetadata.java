package za.co.tebza.toolbox;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;
/** Validate the single official stable release and exact named APK from GitHub metadata. */
final class ReleaseMetadata {
 static String parse(String json)throws Exception{
  JSONObject o=new JSONObject(json);String tag=o.getString("tag_name"),v=ReleasePolicy.stableVersion(tag);
  boolean apk=false;JSONArray assets=o.getJSONArray("assets");
  if(v!=null)for(int i=0;i<assets.length();i++){
   JSONObject a=assets.getJSONObject(i);String name="TebzaToolbox-"+v+".apk";
   if(name.equals(a.optString("name"))&&a.optLong("size",0)>0&&("https://github.com/tbzmike/TebzaToolbox/releases/download/"+tag+"/"+name).equals(a.optString("browser_download_url")))apk=true;
  }
  String result=ReleasePolicy.stableRelease(tag,o.getBoolean("draft"),o.getBoolean("prerelease"),apk);
  if(result==null)throw new IOException("No verified stable release metadata");return result;
 }
}
