package za.co.tebza.toolbox;
import java.net.*;
import java.io.*;
import javax.net.ssl.HttpsURLConnection;
import java.security.MessageDigest;
import java.util.Locale;

/** Bounded, resumable official HTTPS transfer. Test seam is package-private, not an app setting. */
final class UpdateTransfer {
 interface Control {void check()throws IOException;void progress(long bytes);String validator();void validator(String value);}
 interface Connector { Response open(String url,long offset,String validator)throws IOException; }
 interface Response extends Closeable {int code();String header(String name);InputStream body()throws IOException;}
 static class Invalid extends IOException {Invalid(String s){super(s);}}
 static boolean allowed(URL u,boolean first,String official){
  if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||u.getRef()!=null||(u.getPort()!=-1&&u.getPort()!=443))return false;
  String host=u.getHost().toLowerCase(Locale.ROOT);
  if(first)return u.toExternalForm().equals(official);
  return host.equals("release-assets.githubusercontent.com")||host.equals("objects.githubusercontent.com")||host.equals("github-releases.githubusercontent.com")||u.toExternalForm().equals(official);
 }
 interface Opener { URLConnection open(URL url)throws IOException; }
 static Connector https(String official){return https(official,URL::openConnection);}
 static Connector https(String official,Opener opener){return (url,offset,validator)->{
  URL dest=new URL(url);
  for(int i=0;i<6;i++){
   if(!allowed(dest,i==0,official))throw new Invalid("Unsafe release download redirect.");
   HttpsURLConnection c=(HttpsURLConnection)opener.open(dest);c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(15000);
   c.setRequestProperty("User-Agent","TebzaToolbox-updater");c.setRequestProperty("Accept-Encoding","identity");
   if(offset>0){c.setRequestProperty("Range","bytes="+offset+"-");c.setRequestProperty("If-Range",validator);}
   int code;try{code=c.getResponseCode();}catch(IOException e){c.disconnect();throw e;}
   if(code==301||code==302||code==303||code==307||code==308){String loc=c.getHeaderField("Location");c.disconnect();if(loc==null)throw new Invalid("Missing redirect.");dest=new URL(dest,loc);continue;}
   final int status=code;
   return new Response(){public int code(){return status;}public String header(String n){return c.getHeaderField(n);}public InputStream body()throws IOException{return c.getInputStream();}public void close(){c.disconnect();}};
  }throw new Invalid("Too many redirects.");
 };}
 static String strong(String tag){return tag!=null&&tag.length()<=256&&tag.matches("\"[!-~]*\"")?tag:"";}
 static void copy(ReleaseMetadata.Asset a,File file,Control ctl,Connector source)throws IOException{
  ctl.check();long offset=file.length();String validator=ctl.validator();
  if(offset>a.size||offset>0&&strong(validator).isEmpty()){if(!file.delete()&&file.exists())throw new IOException("Cannot discard incomplete download");offset=0;ctl.validator("");}
  if(offset==a.size){ctl.progress(offset);return;}
  try(Response r=source.open(a.url,offset,validator)){
   ctl.check();int status=r.code();String encoding=r.header("Content-Encoding");
   if(encoding!=null&&!encoding.equalsIgnoreCase("identity"))throw new Invalid("Unexpected encoded APK.");
   if(status==200){offset=0;/* Truncate old bytes before committing a new validator. */try(RandomAccessFile reset=new RandomAccessFile(file,"rw")){reset.setLength(0);}ctl.validator(strong(r.header("ETag")));}
   else if(status==206&&offset>0){
    String expected="bytes "+offset+"-"+(a.size-1)+"/"+a.size;
    if(!expected.equals(r.header("Content-Range"))||!validator.equals(strong(r.header("ETag"))))throw new Invalid("Changed or invalid partial download.");
   }else if(status==416)throw new Invalid("The server rejected the saved partial download.");
   else throw new IOException("Download unavailable (HTTP "+status+").");
   String len=r.header("Content-Length");
   if(len!=null)try{if(Long.parseLong(len)!=a.size-offset)throw new Invalid("Unexpected download length.");}catch(NumberFormatException e){throw new Invalid("Invalid download length.");}
   try(RandomAccessFile output=new RandomAccessFile(file,"rw");InputStream body=r.body()){
    output.setLength(offset);output.seek(offset);ctl.progress(offset);
    byte[] buf=new byte[32768];long total=offset;int n;
    while((n=body.read(buf))!=-1){ctl.check();if(n>a.size-total)throw new Invalid("APK exceeds its advertised size.");output.write(buf,0,n);total+=n;ctl.progress(total);}
    if(total!=a.size)throw new IOException("Download ended early.");
    output.getFD().sync();
   }
  }
 }
 static void verify(ReleaseMetadata.Asset a,File f,Control ctl)throws Exception{
  if(f.length()!=a.size)throw new Invalid("APK size mismatch.");
  if(a.digest.isEmpty())return;
  MessageDigest digest=MessageDigest.getInstance("SHA-256");
  try(InputStream in=new FileInputStream(f)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){ctl.check();digest.update(buf,0,n);}}
  StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
  if(!a.digest.equals(hex.toString()))throw new Invalid("APK checksum mismatch.");
 }
}
