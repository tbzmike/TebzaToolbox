package za.co.tebza.toolbox;
public final class UpdatePolicyTest {
 static void check(boolean x){if(!x)throw new AssertionError();}
 static String json(String tag,boolean draft,boolean preview,String url,long size){return "{\"tag_name\":\""+tag+"\",\"draft\":"+draft+",\"prerelease\":"+preview+",\"assets\":[{\"name\":\"TebzaToolbox-"+tag.substring(1)+".apk\",\"size\":"+size+",\"browser_download_url\":\""+url+"\"}]}";}
 static void reject(String input){try{ReleaseMetadata.parse(input);throw new AssertionError("Invalid release accepted");}catch(Exception expected){}}
 public static void main(String[] args)throws Exception{
  check(ReleasePolicy.compare("v0.2.10","0.2.9")>0);
  check(ReleasePolicy.compare("1.0.0","0.99.99")>0);
  check(ReleasePolicy.compare("v0.2.4","0.2.4")==0);
  check(!ReleasePolicy.isNewer("0.2.4","0.2.3"));
  check(!ReleasePolicy.isNewer("0.2.4","0.2.4"));
  check(!ReleasePolicy.isNewer("0.2.4","0.2.5-beta1"));
  check(ReleasePolicy.shouldNotify("0.2.4","0.2.5",null,true,true));
  check(!ReleasePolicy.shouldNotify("0.2.4","0.2.5","0.2.5",true,true));
  check(!ReleasePolicy.shouldNotify("0.2.4","0.2.5","0.2.6",true,true));
  check(ReleasePolicy.shouldNotify("0.2.4","0.2.6","0.2.5",true,true));
  check(!ReleasePolicy.shouldNotify("0.2.4","0.2.5",null,true,false));
  check(!ReleasePolicy.shouldNotify("0.2.4","0.2.5",null,false,true));
  String official="https://github.com/tbzmike/TebzaToolbox/releases/download/v0.2.5/TebzaToolbox-0.2.5.apk";
  check(ReleaseMetadata.parse(json("v0.2.5",false,false,official,123)).equals("0.2.5"));
  reject(json("v0.2.5",true,false,official,123));reject(json("v0.2.5",false,true,official,123));
  reject(json("v0.2.5",false,false,"https://example.org/file.apk",123));reject(json("v0.2.5",false,false,official,0));
  reject("{}");reject("404");reject("<html>offline</html>");
  if(args.length>0)check(ReleaseMetadata.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[0])),java.nio.charset.StandardCharsets.UTF_8)).equals("0.2.3"));
  System.out.println("Stable-release metadata, version ordering, no update, newer release, dedup, disabled/permission and malformed or unavailable metadata passed");
 }
}
