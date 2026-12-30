package za.co.tebza.toolbox;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Explicit, foreground-only HTTP download session on one local interface.
 * The random path is a bearer secret, not encryption. Never exposes a filesystem path. */
final class LocalTransfer implements Closeable {
    interface Source {
        String name();
        long size();
        InputStream open() throws IOException;
    }
    interface Listener { void status(long bytes, int finished, String message); }
    private final List<Source> sources;
    private final Listener listener;
    private final ServerSocket server;
    private final AtomicBoolean open = new AtomicBoolean(true);
    private final String secret;
    private final Inet4Address address;
    private final int prefix;
    private final long timeoutMs;
    private volatile Socket client;
    private volatile InputStream reading;
    private volatile long total;
    private volatile int finished;
    private final Set<Integer> finishedIndices=new HashSet<>();
    private Timer expiration;
    private Thread thread;
    LocalTransfer(Inet4Address address, int prefix, List<Source> sources, Listener listener) throws IOException {
        this(address,prefix,sources,listener,20*60*1000L);
    }
    LocalTransfer(Inet4Address address, int prefix, List<Source> sources, Listener listener,long timeoutMs) throws IOException {
        if (timeoutMs<=0 || prefix < 1 || prefix > 32 || sources.isEmpty() || sources.size() > 100) throw new IOException("Invalid local session");
        this.address = address; this.prefix = prefix; this.timeoutMs=timeoutMs; this.sources = new ArrayList<>(sources); this.listener = listener;
        byte[] entropy = new byte[24]; new SecureRandom().nextBytes(entropy);
        StringBuilder key = new StringBuilder();
        for (byte b : entropy) key.append(String.format(Locale.ROOT, "%02x", b & 255));
        secret = "/" + key + "/";
        server = new ServerSocket();
        try { server.bind(new InetSocketAddress(address, 0), 4); }
        catch(IOException e) { server.close(); throw e; }
    }
    String url() { return "http://" + address.getHostAddress() + ":" + server.getLocalPort() + secret; }
    boolean isOpen() { return open.get(); }
    synchronized void start() {
        if (thread != null || !open.get()) return;
        thread = new Thread(this::serve, "Toolbox-local-transfer");
        expiration=new Timer("Toolbox-transfer-expiry",true);
        thread.start();
        expiration.schedule(new TimerTask(){public void run(){if(open.get()){close();listener.status(total,finished,"Local link expired after 20 minutes.");}}},timeoutMs);
    }
    private boolean sameNetwork(InetAddress peer) {
        if (!(peer instanceof Inet4Address)) return false;
        byte[] a = address.getAddress(), b = peer.getAddress();
        for(int i = 0; i < prefix; i++) if(((a[i/8] ^ b[i/8]) & (128 >> (i%8))) != 0) return false;
        return true;
    }
    private void emit(String text) { if(open.get()) listener.status(total, finished, text); }
    private void serve() {
        try {
            while(open.get()) {
                Socket socket = server.accept();
                client = socket;
                try {
                    if (!open.get()) break;
                    if (!sameNetwork(socket.getInetAddress())) continue;
                    socket.setSoTimeout(10000);
                    request(socket);
                } catch (IOException e) { emit("Connection interrupted; recipient can retry."); }
                finally { closeQuietly(socket); client=null; }
            }
        } catch (IOException ignored) {
            if(open.get()){close();listener.status(total,finished,"Local session stopped unexpectedly.");}
        } finally { close(); }
    }
    // A hard cap prevents a stalled or adversarial browser using unbounded memory.
    private String line(InputStream in, int max,long deadline) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        while(bytes.size() <= max) {
            if(System.nanoTime()>deadline)throw new IOException("Request timed out");
            int c = in.read();
            if(c < 0) throw new EOFException();
            if(c == '\n') return new String(bytes.toByteArray(), StandardCharsets.US_ASCII).replace("\r","");
            if(c > 127) throw new IOException("Non-ASCII request");
            bytes.write(c);
        }
        throw new IOException("Header too long");
    }
    private void request(Socket socket) throws IOException {
        InputStream input = new BufferedInputStream(socket.getInputStream());
        OutputStream output = new BufferedOutputStream(socket.getOutputStream());
        long deadline=System.nanoTime()+10000000000L;
        String[] request = line(input, 2048,deadline).split(" ");
        int headerLength=0;
        for (;;) {
            String h = line(input, 2048,deadline);
            if (h.isEmpty()) break;
            if((headerLength += h.length()+2) > 8192) throw new IOException("Request too large");
        }
        if(request.length != 3 || !"GET".equals(request[0])) { respond(output, "405 Method Not Allowed", "Not supported"); return; }
        String path=request[1];
        if(path.equals(secret)) { index(output); return; }
        if(!path.startsWith(secret + "f/")) { respond(output,"404 Not Found","Not found"); return; }
        String index=path.substring((secret + "f/").length());
        if(!index.matches("[0-9]{1,3}")) { respond(output,"404 Not Found","Not found"); return; }
        int i=Integer.parseInt(index);
        if(i >= sources.size()) { respond(output,"404 Not Found","Not found"); return; }
        Source source=sources.get(i);
        // Open before sending success headers; failures are explicit.
        InputStream stream;
        try { stream=source.open(); if(stream==null) throw new IOException("File unavailable"); }
        catch(IOException | RuntimeException e) { respond(output,"403 Forbidden","File unavailable. Ask sender to select it again."); return; }
        reading=stream;
        try (InputStream file=stream) {
            String fallback=source.name().replaceAll("[^A-Za-z0-9._-]","_");
            if(fallback.isEmpty()) fallback="download";
            String encoded=URLEncoder.encode(source.name(),"UTF-8").replace("+","%20");
            String headers="Content-Disposition: attachment; filename=\""+fallback+"\"; filename*=UTF-8''"+encoded+"\r\n";
            // Sizes from cloud-backed providers can be stale or unknown. Connection close
            // provides HTTP framing; known length enables browser progress & truncation detection.
            if(source.size() >= 0) headers+="Content-Length: "+source.size()+"\r\n";
            head(output,"200 OK","application/octet-stream",headers);
            output.flush();
            byte[] buffer=new byte[64*1024]; long sent=0, last=0;
            while(open.get()) {
                int n=file.read(buffer); if(n<0) break; if(n==0) continue;
                if(source.size()>=0 && sent+n>source.size()) throw new IOException("Changed file size");
                output.write(buffer,0,n); sent+=n; total+=n;
                long now=System.nanoTime();
                if(now-last>250000000L){ emit("Sending "+source.name()); last=now; }
            }
            if(!open.get()) return;
            if(source.size()>=0 && sent!=source.size()) throw new IOException("Changed file size");
            output.flush(); if(finishedIndices.add(i))finished++;
            emit("Download sent. Confirm it arrived on the receiving device.");
        } finally { reading=null; }
    }
    private void index(OutputStream out) throws IOException {
        StringBuilder page=new StringBuilder("<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>Tebza Toolbox transfer</title><style>body{font:16px system-ui;margin:2rem;max-width:38rem;color:#142440}a{display:block;margin:1rem 0;padding:1rem;border:1px solid #ced5e3;border-radius:12px;color:#185cc5;overflow-wrap:anywhere}small{display:block;color:#556581}</style><h1>Receive files</h1><p>Tap a file to download it. Keep the sending phone open. This private link works over the local network only.</p>");
        for(int i=0;i<sources.size();i++) {
            Source s=sources.get(i);
            page.append("<a rel=noreferrer href='").append(secret).append("f/").append(i).append("'>").append(escape(s.name())).append("<small>").append(s.size()<0?"Unknown size":s.size()+" bytes").append("</small></a>");
        }
        byte[] data=page.toString().getBytes(StandardCharsets.UTF_8);
        head(out,"200 OK","text/html; charset=utf-8","Content-Length: "+data.length+"\r\n");
        out.write(data); out.flush();
    }
    private static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
    private void respond(OutputStream out,String status,String message)throws IOException {
        byte[] data=message.getBytes(StandardCharsets.UTF_8);
        head(out,status,"text/plain; charset=utf-8","Content-Length: "+data.length+"\r\n");out.write(data);out.flush();
    }
    private void head(OutputStream out,String status,String type,String extra)throws IOException {
        out.write(("HTTP/1.0 "+status+"\r\nContent-Type: "+type+"\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'\r\n"+extra+"\r\n").getBytes(StandardCharsets.US_ASCII));
    }
    @Override public void close() {
        if(!open.getAndSet(false)) return;
        if(expiration!=null)expiration.cancel();closeQuietly(server);closeQuietly(client);
        InputStream r=reading;if(r!=null){Thread cleanup=new Thread(()->closeQuietly(r),"Toolbox-transfer-close");cleanup.setDaemon(true);cleanup.start();}
    }
    private static void closeQuietly(Closeable c) { if(c!=null) try{c.close();}catch(IOException ignored){} }
}
