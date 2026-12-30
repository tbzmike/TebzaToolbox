package za.co.tebza.toolbox;
import java.net.*;
import java.io.*;
import java.util.*;
import java.security.*;
import java.util.concurrent.atomic.*;

public final class LocalTransferTest {
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
    static class Data implements LocalTransfer.Source {
        final String name; final int count; final long size;
        Data(String n,int c,long s){name=n;count=c;size=s;}
        public String name(){return name;}public long size(){return size;}
        public InputStream open(){return new InputStream(){
            int left=count,position=0;
            public int read(){if(left==0)return -1;left--;return (position++)&255;}
            public int read(byte[] b,int off,int len){
                if(left==0)return -1;int n=Math.min(len,left);for(int i=0;i<n;i++)b[off+i]=(byte)(position++);left-=n;return n;
            }
        };}
    }
    static HttpURLConnection get(String url)throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(3000);c.setReadTimeout(3000);return c;
    }
    static byte[] bytes(HttpURLConnection c)throws Exception{
        try(InputStream i=c.getInputStream();ByteArrayOutputStream o=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=i.read(b))>=0)o.write(b,0,n);return o.toByteArray();}
    }
    static byte[] digest(InputStream i)throws Exception{
        try(InputStream input=i){MessageDigest md=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];int n;while((n=input.read(b))>=0)md.update(b,0,n);return md.digest();}
    }
    public static void main(String[] args)throws Exception{
        Inet4Address localhost=(Inet4Address)InetAddress.getByName("127.0.0.1");
        Data big=new Data("large <file> 漢字.bin",25_000_000,25_000_000),empty=new Data("empty",0,0),unknown=new Data("unknown",1024,-1);
        AtomicInteger complete=new AtomicInteger();AtomicLong sent=new AtomicLong();
        LocalTransfer t=new LocalTransfer(localhost,8,Arrays.asList(big,empty,unknown),(b,d,m)->{sent.set(b);complete.set(d);});
        t.start();String url=t.url(),base=url.substring(0,url.indexOf('/',7));
        try{
            check(url.length()>base.length()+45,"secret length");
            check(get(base+"/").getResponseCode()==404,"unauthorized index");
            check(get(url+"../f/0").getResponseCode()==404,"path traversal rejected");
            check(get(url+"f/999").getResponseCode()==404,"unknown file id");
            HttpURLConnection i=get(url);String html=new String(bytes(i),"UTF-8");
            check(html.contains("&lt;file&gt;")&&!html.contains("large <file>"),"escaped names");
            check(i.getHeaderField("Cache-Control").equals("no-store"),"no cache");
            HttpURLConnection large=get(url+"f/0");
            check(large.getContentLengthLong()==big.size(),"content length for large stream");
            check(large.getHeaderField("Content-Disposition").contains("attachment"),"attachment header");
            check(Arrays.equals(digest(large.getInputStream()),digest(big.open())),"large streamed SHA256");
            check(bytes(get(url+"f/1")).length==0,"zero byte");
            check(bytes(get(url+"f/2")).length==1024,"unknown size");
            check(bytes(get(url+"f/1")).length==0,"repeat download");
            for(int n=0;n<20&&complete.get()!=3;n++)Thread.sleep(100);
            check(complete.get()==3,"unique downloaded count");
            check(sent.get()==25_001_024L,"progress actual total");
            HttpURLConnection bad=get(url);bad.setRequestMethod("POST");check(bad.getResponseCode()==405,"receive not allowed");
            System.out.println("PASS actual HTTP stream: 25 MB checksum, empty and unknown lengths, escaped names, token access, no POST, unique downloads");
        }finally{t.close();}
        check(!t.isOpen(),"explicit close");
        boolean blocked=false;try{get(url).getResponseCode();}catch(IOException e){blocked=true;}check(blocked,"listener closed");
        LocalTransfer expired=new LocalTransfer(localhost,8,Collections.singletonList(empty),(b,d,m)->{},150);
        expired.start();Thread.sleep(400);check(!expired.isOpen(),"absolute expiry");
        blocked=false;try{get(expired.url()).getResponseCode();}catch(IOException e){blocked=true;}check(blocked,"expired link not reachable");
        System.out.println("PASS explicit stop and expiration close listener");
    }
}
