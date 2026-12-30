package za.co.tebza.toolbox;
import java.io.*;
import java.net.URL;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
public final class UpdateTransferTest{
 static void check(boolean x,String s){if(!x)throw new AssertionError(s);}
 static class Track implements UpdateTransfer.Control{
  String e="";long p;boolean cancel;
  public void check()throws IOException{if(cancel)throw new InterruptedIOException();}
  public void progress(long n){p=n;}
  public String validator(){return e;}
  public void validator(String v){e=v;}
 }
 static UpdateTransfer.Response response(int status,byte[] bytes,String len,String etag,String range){
  return new UpdateTransfer.Response(){public int code(){return status;}public String header(String n){return n.equals("Content-Length")?len:n.equals("ETag")?etag:n.equals("Content-Range")?range:null;}public InputStream body(){return new ByteArrayInputStream(bytes);}public void close(){}};
 }
 static void reject(Throwing run)throws Exception{try{run.go();throw new AssertionError("Unexpected acceptance");}catch(IOException yes){}}
 interface Throwing{void go()throws Exception;}
 public static void main(String[] args)throws Exception{
  byte[] bytes=new byte[100003];new Random(42).nextBytes(bytes);
  StringBuilder hash=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))hash.append(String.format("%02x",b&255));
  String u=ReleaseMetadata.official("0.2.14");ReleaseMetadata.Asset a=new ReleaseMetadata.Asset("0.2.14",u,bytes.length,hash.toString());
  check(ReleaseMetadata.Asset.restore(a.json()).digest.equals(a.digest),"metadata persistence");Track t=new Track();
  File f=File.createTempFile("toolbox-update",".apk");f.deleteOnExit();
  UpdateTransfer.copy(a,f,t,(url,offset,e)->response(200,bytes,"100003","\"test\"",null));UpdateTransfer.verify(a,f,t);check(t.p==bytes.length&&Arrays.equals(Files.readAllBytes(f.toPath()),bytes),"complete exact bytes");
  Files.write(f.toPath(),Arrays.copyOf(bytes,40000));t.e="\"test\"";
  UpdateTransfer.copy(a,f,t,(url,offset,e)->{check(offset==40000&&e.equals("\"test\""),"range validator");return response(206,Arrays.copyOfRange(bytes,40000,bytes.length),"60003",e,"bytes 40000-100002/100003");});UpdateTransfer.verify(a,f,t);
  Files.write(f.toPath(),Arrays.copyOf(bytes,40000));t.e="\"stale\"";UpdateTransfer.copy(a,f,t,(url,offset,e)->response(200,bytes,"100003","\"fresh\"",null));check(t.e.equals("\"fresh\"")&&f.length()==bytes.length,"server ignored range safely restarted");
  Files.write(f.toPath(),Arrays.copyOf(bytes,40000));t.e="\"test\"";
  reject(()->UpdateTransfer.copy(a,f,t,(url,offset,e)->response(206,Arrays.copyOfRange(bytes,40000,bytes.length),"60003","\"changed\"","bytes 40000-100002/100003")));
  reject(()->UpdateTransfer.copy(a,f,t,(url,offset,e)->response(206,Arrays.copyOfRange(bytes,40000,bytes.length),"60003",e,"bytes 40001-100002/100003")));
  reject(()->UpdateTransfer.copy(a,f,t,(url,offset,e)->response(416,new byte[0],"0",null,null)));
  f.delete();reject(()->UpdateTransfer.copy(a,f,t,(url,offset,e)->response(200,Arrays.copyOf(bytes,40000),"100003","\"test\"",null)));check(f.length()==40000,"short transfer retained partial");
  reject(()->UpdateTransfer.copy(a,f,t,(url,offset,e)->response(200,Arrays.copyOf(bytes,100004),null,"\"test\"",null)));
  Files.write(f.toPath(),new byte[100003]);reject(()->UpdateTransfer.verify(a,f,t));t.cancel=true;reject(()->UpdateTransfer.copy(a,f,t,(url,offset,e)->{throw new AssertionError();}));t.cancel=false;
  check(UpdateTransfer.allowed(new URL(u),true,u),"official origin");check(UpdateTransfer.allowed(new URL("https://release-assets.githubusercontent.com/signed-path?x=1"),false,u),"GitHub CDN");
  for(String bad:new String[]{"http://github.com/file.apk","https://github.com.evil.test/file.apk","https://release-assets.githubusercontent.com.evil.test/foo","https://foo@release-assets.githubusercontent.com/foo","https://release-assets.githubusercontent.com:444/foo","https://github.com/other/repo/file.apk"})check(!UpdateTransfer.allowed(new URL(bad),false,u),bad);
  if(args.length==1){
   ReleaseMetadata.Asset live=ReleaseMetadata.asset(new String(Files.readAllBytes(new File(args[0]).toPath()),java.nio.charset.StandardCharsets.UTF_8));check(live.version.equals("0.2.12"),"live baseline stable release");
   File pub=File.createTempFile("toolbox-real",".apk");try{Track n=new Track();UpdateTransfer.copy(live,pub,n,UpdateTransfer.https(live.url));UpdateTransfer.verify(live,pub,n);check(n.p==live.size,"actual bytes");System.out.println("PASS actual official HTTPS release asset download and digest "+live.version+" "+live.size+" bytes");}finally{pub.delete();}
  }
  System.out.println("PASS metadata/size/hash, complete/range/restart, truncation, oversize, changed validator/range, cancellation and redirect allowlist");
 }
}
