package za.co.tebza.toolbox;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.util.AtomicFile;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;
import org.json.*;

/** Local-only, explicit document-tree grants. Never accesses app-private WhatsApp storage. */
final class WaMediaStore {
    static final int MAX_ENTRIES=50000,MAX_MUTATION=5000,MAX_DEPTH=32;
    static final String DIR=Document.MIME_TYPE_DIR;
    static final String[] COL={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED,Document.COLUMN_FLAGS};
    final Context c;final ContentResolver resolver;final SharedPreferences prefs;final File trash;
    interface Progress {void text(String s);}
    static final class Account {
        final Uri tree;final String root,label;
        Account(Uri t){tree=t;root=DocumentsContract.getTreeDocumentId(t);label=WaMediaPolicy.accountKind(root);}
        String title(){return label+" · "+root;}
    }
    static final class Entry {
        final Account account;final String id,parent,name,mime;final long size,modified;final int flags;
        Entry(Account a,String id,String parent,String name,String mime,long size,long modified,int flags){
            account=a;this.id=id;this.parent=parent;this.name=name;this.mime=mime;this.size=size;this.modified=modified;this.flags=flags;
        }
        boolean dir(){return DIR.equals(mime);}
        Uri uri(){return DocumentsContract.buildDocumentUriUsingTree(account.tree,id);}
        String key(){return account.tree.toString()+"|"+id;}
        String relative(){return id.substring(account.root.length()+1);}
        String location(){return account.label+" / "+relative();}
    }
    static final class Scan {
        final List<Entry> files=new ArrayList<>(),directories=new ArrayList<>();final List<String> notes=new ArrayList<>();
        final List<Source> sources=new ArrayList<>();
        boolean partial;
    }
    /** Exact known public media-root candidates; never traverses storage without a tree grant. */
    static final class Source {
        final String root,label; final boolean detected,granted,writable;
        Source(String root,boolean detected,boolean granted,boolean writable){
            this.root=root;label=WaMediaPolicy.accountKind(root);this.detected=detected;this.granted=granted;this.writable=writable;
        }
        String title(){return label+" · "+root;}
    }
    static final class Report {
        final String title;int selected,success,skipped,failed;long removed,held,released;final List<String> details=new ArrayList<>();
        Report(String title,int selected){this.title=title;this.selected=selected;}
        void good(String text){success++;details.add("OK · "+text);}
        void skip(String text){skipped++;details.add("Skipped · "+text);}
        void fail(String text){failed++;details.add("Failed · "+text);}
        String summary(){return title+"\nSelected "+selected+" · Completed "+success+" · Skipped "+skipped+" · Failed "+failed+
                "\nRemoved from WhatsApp media: "+bytes(removed)+"\nBackup/trash bytes created: "+bytes(held)+
                "\nPrivate trash bytes permanently removed: "+bytes(released)+
                "\nSpace physically reclaimed is not guaranteed until backups/trash on that volume are removed.";}
        String text(){StringBuilder b=new StringBuilder(summary());for(String s:details)b.append("\n").append(s);return b.toString();}
    }
    static String bytes(long n){if(n<0)return "Unknown";if(n<1024)return n+" B";if(n<1024L*1024)return String.format(Locale.ROOT,"%.1f KB",n/1024d);if(n<1024L*1024*1024)return String.format(Locale.ROOT,"%.1f MB",n/1048576d);return String.format(Locale.ROOT,"%.2f GB",n/1073741824d);}
    static String error(Throwable t){String s=t.getMessage();if(s==null||s.trim().isEmpty())s=t.getClass().getSimpleName();return s.length()>240?s.substring(0,240):s;}
    WaMediaStore(Context ctx){c=ctx.getApplicationContext();resolver=c.getContentResolver();prefs=c.getSharedPreferences("whatsapp_cleaner",0);trash=new File(c.getFilesDir(),"whatsapp-cleaner-hold");}
    static void check(AtomicBoolean canceled)throws IOException{if(canceled.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Canceled");}
    static boolean externalTree(Uri t){return t!=null&&"content".equals(t.getScheme())&&WaMediaPolicy.AUTHORITY.equals(t.getAuthority())&&DocumentsContract.isTreeUri(t);}
    boolean granted(Uri tree,boolean write){
        if(!externalTree(tree))return false;
        try{for(UriPermission p:resolver.getPersistedUriPermissions())if(p.getUri().equals(tree)&&p.isReadPermission()&&(!write||p.isWritePermission()))return true;}catch(RuntimeException ignored){}
        return false;
    }
    Set<String> accountsStored(){return new LinkedHashSet<>(prefs.getStringSet("accounts",Collections.emptySet()));}
    List<Account> accounts(){List<Account> a=new ArrayList<>();for(String v:accountsStored())try{Uri t=Uri.parse(v);if(externalTree(t)){Account x=new Account(t);if(x.label!=null)a.add(x);}}catch(RuntimeException ignored){}a.sort(Comparator.comparing(x->x.root));return a;}
    /** Automatic discovery only touches exact known shared media directory metadata,
     * plus exact already-authorized persisted URI grants. No recursive storage probe,
     * package-private paths, broad storage permission, or MediaStore library scan. */
    List<Source> discover(AtomicBoolean cancel)throws IOException{
        LinkedHashMap<String,Source> found=new LinkedHashMap<>();
        Set<String> saved=accountsStored();
        Set<String> ignoredAccounts=new HashSet<>(prefs.getStringSet("ignored_accounts",Collections.emptySet()));
        try{
            for(UriPermission permission:resolver.getPersistedUriPermissions()){
                check(cancel);
                Uri t=permission.getUri();
                if(!permission.isReadPermission()||!externalTree(t)||ignoredAccounts.contains(t.toString()))continue;
                String id=DocumentsContract.getTreeDocumentId(t);
                if(!WaMediaPolicy.validRoot(id))continue;
                // Canonical exact media grant only, never convert a broader grant into an account.
                if(!saved.contains(t.toString())){
                    boolean overlap=false;
                    for(String v:saved)try{
                        Uri old=Uri.parse(v);if(!externalTree(old))continue;
                        String q=DocumentsContract.getTreeDocumentId(old);
                        if(id.equals(q)||id.startsWith(q+"/")||q.startsWith(id+"/")){overlap=true;break;}
                    }catch(RuntimeException ignored){}
                    if(overlap)continue;
                    Account a=new Account(t);
                    try{Entry e=query(a,id,null);if(e==null||!e.dir())continue;}
                    catch(IOException inaccessible){continue;}
                    saved.add(t.toString());
                }
                found.put(id,new Source(id,true,true,permission.isWritePermission()));
            }
        }catch(RuntimeException ignored){}
        if(!saved.equals(accountsStored())&&!prefs.edit().putStringSet("accounts",saved).commit())
            throw new IOException("Could not remember authorized media folder");
        // Still show previously selected but revoked folders; never pretend they were scanned.
        for(Account a:accounts()){
            check(cancel);found.put(a.root,new Source(a.root,true,granted(a.tree,false),granted(a.tree,true)));
        }
        Map<String,File> volumes=new LinkedHashMap<>();
        volumes.put("primary",Environment.getExternalStorageDirectory());
        if(Build.VERSION.SDK_INT>=30)try{
            android.os.storage.StorageManager sm=c.getSystemService(android.os.storage.StorageManager.class);
            if(sm!=null)for(android.os.storage.StorageVolume v:sm.getStorageVolumes()){
                String id=v.isPrimary()?"primary":v.getUuid();
                File path=v.getDirectory();
                if(id!=null&&path!=null&&WaMediaPolicy.parts(id+":")!=null)volumes.put(id,path);
            }
        }catch(RuntimeException ignored){}
        boolean regular=installed("com.whatsapp"),business=installed("com.whatsapp.w4b");
        for(Map.Entry<String,File> v:volumes.entrySet()){
            check(cancel);
            for(int n=0;n<4;n++){
                boolean biz=(n&1)!=0,modern=n<2;
                String name=biz?"WhatsApp Business":"WhatsApp";
                String path=modern?"Android/media/"+(biz?"com.whatsapp.w4b":"com.whatsapp")+"/"+name+"/Media":name+"/Media";
                String id=v.getKey()+":"+path;
                if(found.containsKey(id)||!WaMediaPolicy.validRoot(id))continue;
                // Metadata-only exact path existence; false can mean restricted, not absent.
                boolean exists=false;try{exists=new File(v.getValue(),path).isDirectory();}catch(RuntimeException ignored){}
                boolean likely=modern&&"primary".equals(v.getKey())&&(biz?business:regular);
                if(exists||likely)found.put(id,new Source(id,exists,false,false));
            }
        }
        // A focused modern-path fallback remains available even if Android hides metadata
        // or WhatsApp isn't installed in this profile (e.g. imported/retained media).
        for(String path:new String[]{"primary:Android/media/com.whatsapp/WhatsApp/Media","primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media"})
            if(!found.containsKey(path))found.put(path,new Source(path,false,false,false));
        List<Source> out=new ArrayList<>(found.values());
        out.sort(Comparator.comparing((Source x)->!x.granted).thenComparing(x->!x.detected).thenComparing(x->x.root));
        return out;
    }
    private boolean installed(String pkg){try{c.getPackageManager().getApplicationInfo(pkg,0);return true;}catch(Exception ignored){return false;}}
    Set<String> pins(){return new HashSet<>(prefs.getStringSet("pins",Collections.emptySet()));}
    synchronized boolean pinned(Entry e){return prefs.getStringSet("pins",Collections.emptySet()).contains(e.key());}
    synchronized void pin(Entry e,boolean protect){Set<String> s=pins();if(protect)s.add(e.key());else s.remove(e.key());prefs.edit().putStringSet("pins",s).commit();}
    void acceptAccount(Intent i)throws IOException{
        Uri tree=i==null?null:i.getData();
        if(!externalTree(tree)||!WaMediaPolicy.validRoot(DocumentsContract.getTreeDocumentId(tree)))throw new IOException("Choose the exact WhatsApp or WhatsApp Business Media folder in device storage, not the parent, Databases or Backups.");
        Account a=new Account(tree);
        for(Account existing:accounts())if(!existing.tree.equals(tree)&&(a.root.equals(existing.root)||a.root.startsWith(existing.root+"/")||existing.root.startsWith(a.root+"/")))throw new IOException("Media folders overlap an existing account grant. Choose distinct account media roots.");
        int previous=grantFlags(tree);
        try{
            take(tree,i);
            if(!granted(tree,false))throw new IOException("Android did not grant durable read access");
            Entry root=query(a,a.root,null);
            if(root==null||!root.dir())throw new IOException("Selected media folder unavailable");
            Set<String> set=accountsStored();set.add(tree.toString());Set<String> ignoredAccounts=new HashSet<>(prefs.getStringSet("ignored_accounts",Collections.emptySet()));ignoredAccounts.remove(tree.toString());if(!prefs.edit().putStringSet("accounts",set).putStringSet("ignored_accounts",ignoredAccounts).commit())throw new IOException("Could not save folder permission");
        }catch(IOException|RuntimeException x){releaseNew(tree,previous);throw x;}
    }
    void forget(Account a){Set<String> set=accountsStored();set.remove(a.tree.toString());Set<String> ignoredAccounts=new HashSet<>(prefs.getStringSet("ignored_accounts",Collections.emptySet()));ignoredAccounts.add(a.tree.toString());prefs.edit().putStringSet("accounts",set).putStringSet("ignored_accounts",ignoredAccounts).commit();
        try{int f=0;for(UriPermission p:resolver.getPersistedUriPermissions())if(p.getUri().equals(a.tree)){if(p.isReadPermission())f|=Intent.FLAG_GRANT_READ_URI_PERMISSION;if(p.isWritePermission())f|=Intent.FLAG_GRANT_WRITE_URI_PERMISSION;}if(f!=0)resolver.releasePersistableUriPermission(a.tree,f);}catch(RuntimeException ignored){}
    }
    private int grantFlags(Uri tree){int f=0;try{for(UriPermission p:resolver.getPersistedUriPermissions())if(p.getUri().equals(tree)){if(p.isReadPermission())f|=Intent.FLAG_GRANT_READ_URI_PERMISSION;if(p.isWritePermission())f|=Intent.FLAG_GRANT_WRITE_URI_PERMISSION;}}catch(RuntimeException ignored){}return f;}
    private void releaseNew(Uri tree,int previous){int extra=grantFlags(tree)&~previous;if(extra!=0)try{resolver.releasePersistableUriPermission(tree,extra);}catch(RuntimeException ignored){}}
    void take(Uri tree,Intent i)throws IOException{
        int f=i.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if((f&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0)throw new IOException("No read permission");
        try{resolver.takePersistableUriPermission(tree,f);}catch(SecurityException e){try{resolver.takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(RuntimeException denied){throw new IOException("Folder permission denied",denied);}}
    }
    private boolean active(Account a,boolean write){return a!=null&&a.label!=null&&WaMediaPolicy.validRoot(a.root)&&accountsStored().contains(a.tree.toString())&&granted(a.tree,write);}
    private Entry row(Account a,String parent,Cursor k){return new Entry(a,k.getString(0),parent,k.getString(1),k.getString(2),k.isNull(3)?-1:k.getLong(3),k.isNull(4)?0:k.getLong(4),k.isNull(5)?0:k.getInt(5));}
    private Entry query(Account a,String id,String parent)throws IOException{
        if(!externalTree(a.tree)||!granted(a.tree,false)||(!a.root.equals(id)&&!WaMediaPolicy.descendant(a.root,id)))throw new IOException("Media root permission unavailable");
        try(Cursor k=resolver.query(DocumentsContract.buildDocumentUriUsingTree(a.tree,id),COL,null,null,null)){
            if(k==null||!k.moveToFirst())return null;Entry e=row(a,parent,k);
            if(!id.equals(e.id))throw new IOException("Provider returned a different document");
            if(parent!=null&&!WaMediaPolicy.immediate(a.root,parent,e.id,e.name))throw new IOException("Document outside exact media folder");
            return e;
        }catch(RuntimeException e){throw new IOException("Storage unavailable or permission denied",e);}
    }
    Scan scan(AtomicBoolean canceled,Progress progress)throws IOException{
        Scan result=new Scan();
        result.sources.addAll(discover(canceled));
        for(Account a:accounts()){
            check(canceled);if(!active(a,false)){result.notes.add(a.title()+" · Permission missing. Grant folder again.");result.partial=true;continue;}
            try{
                Entry r=query(a,a.root,null);if(r==null||!r.dir())throw new IOException("Media folder no longer available");
                ArrayDeque<Entry> dirs=new ArrayDeque<>();dirs.add(r);
                Set<String> seen=new HashSet<>();seen.add(r.id);
                while(!dirs.isEmpty()){
                    check(canceled);Entry parent=dirs.remove();if(parent.id.split("/",-1).length>MAX_DEPTH){result.partial=true;continue;}
                    try(Cursor k=resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(a.tree,parent.id),COL,null,null,null)){
                        if(k==null)throw new IOException("No listing permission");
                        while(k.moveToNext()){
                            check(canceled);Entry e=row(a,parent.id,k);
                            if(!WaMediaPolicy.immediate(a.root,parent.id,e.id,e.name)||!seen.add(e.id)||e.mime==null)continue;
                            if(result.files.size()+result.directories.size()>=MAX_ENTRIES){result.partial=true;break;}
                            if(e.dir()){dirs.add(e);result.directories.add(e);}
                            else result.files.add(e);
                        }
                    }catch(RuntimeException|IOException unavailable){if(canceled.get())throw new InterruptedIOException("Canceled");result.partial=true;result.notes.add("Skipped folder "+parent.name+": "+error(unavailable));}
                    progress.text("Scanning "+a.label+" · "+result.files.size()+" files");
                    if(result.files.size()+result.directories.size()>=MAX_ENTRIES)break;
                }
            }catch(IOException e){if(canceled.get())throw e;result.notes.add(a.title()+" · "+error(e));result.partial=true;}
            if(result.files.size()+result.directories.size()>=MAX_ENTRIES)break;
        }
        return result;
    }
    Entry live(Entry e,boolean write)throws IOException{
        if(!active(e.account,write)||!WaMediaPolicy.immediate(e.account.root,e.parent,e.id,e.name))throw new IOException("Folder or write permission unavailable");
        Entry l=query(e.account,e.id,e.parent);
        if(l==null||l.dir()!=e.dir()||!e.name.equals(l.name)||!e.mime.equals(l.mime)||e.size>=0&&l.size!=e.size||
                e.modified>0&&l.modified!=e.modified)throw new IOException("Document changed or disappeared; scan again");
        return l;
    }
    static final class Digest {
        final String sha;final long size;
        Digest(String sha,long size){this.sha=sha;this.size=size;}
        boolean same(Digest d){return d!=null&&size==d.size&&sha.equals(d.sha);}
    }
    private static Digest stream(InputStream in,OutputStream out,AtomicBoolean cancel)throws Exception{
        if(in==null)throw new IOException("Cannot read file");MessageDigest md=MessageDigest.getInstance("SHA-256");
        byte[] buf=new byte[128*1024];long n=0;int len;
        while((len=in.read(buf))!=-1){check(cancel);if(len==0)continue;md.update(buf,0,len);n+=len;if(out!=null)out.write(buf,0,len);}
        check(cancel);StringBuilder hex=new StringBuilder();for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));return new Digest(hex.toString(),n);
    }
    private Digest digest(Uri u,AtomicBoolean cancel)throws Exception{try(InputStream in=resolver.openInputStream(u)){return stream(in,null,cancel);}}
    private static Digest digest(File f,AtomicBoolean cancel)throws Exception{try(InputStream in=new FileInputStream(f)){return stream(in,null,cancel);}}
    private Digest sourceCopy(Entry e,OutputStream out,AtomicBoolean cancel)throws Exception{
        Entry l=live(e,false);
        if(l.dir())throw new IOException("Selected entry is a folder");
        Digest d;try(InputStream in=resolver.openInputStream(l.uri())){d=stream(in,out,cancel);}
        if(l.size>=0&&d.size!=l.size)throw new IOException("File changed during read");
        live(e,false);return d;
    }
    static final class DuplicateIndex {
        final Map<String,Integer> counts=new HashMap<>();
        final Set<String> removable=new LinkedHashSet<>();
    }
    DuplicateIndex duplicateIndex(List<Entry> list,AtomicBoolean cancel,Progress progress)throws Exception{
        Map<Long,List<Entry>> sizes=new HashMap<>();for(Entry e:list){check(cancel);if(e.size>=0)sizes.computeIfAbsent(e.size,k->new ArrayList<>()).add(e);}
        Map<String,List<WaMediaPolicy.Candidate>> byHash=new HashMap<>();int n=0;
        for(List<Entry> possible:sizes.values())if(possible.size()>1)for(Entry e:possible){
            check(cancel);progress.text("Checking exact duplicate contents · "+(++n));
            try{Digest h=sourceCopy(e,null,cancel);String key=h.size+":"+h.sha;byHash.computeIfAbsent(key,k->new ArrayList<>()).add(new WaMediaPolicy.Candidate(e.key(),e.modified,pinned(e)));}
            catch(Exception failed){if(cancel.get())throw failed;/* unreadable never selected */}
        }
        DuplicateIndex result=new DuplicateIndex();
        for(List<WaMediaPolicy.Candidate> exact:byHash.values())if(exact.size()>1){
            for(WaMediaPolicy.Candidate item:exact)result.counts.put(item.key,exact.size());
            result.removable.addAll(WaMediaPolicy.laterDuplicates(exact));
        }
        return result;
    }
    Set<String> duplicates(List<Entry> list,AtomicBoolean cancel,Progress progress)throws Exception{return duplicateIndex(list,cancel,progress).removable;}
    static final class Hold {
        final File folder,payload;final Entry e;final Digest digest;final boolean removed;
        Hold(File folder,Entry e,Digest d,boolean removed){this.folder=folder;payload=new File(folder,"content");this.e=e;digest=d;this.removed=removed;}
    }
    private void journal(Hold h)throws Exception{
        JSONObject j=new JSONObject().put("tree",h.e.account.tree.toString()).put("id",h.e.id).put("parent",h.e.parent).put("name",h.e.name)
            .put("mime",h.e.mime).put("size",h.e.size).put("modified",h.e.modified).put("hash",h.digest.sha).put("bytes",h.digest.size).put("removed",h.removed);
        AtomicFile file=new AtomicFile(new File(h.folder,"record.json"));FileOutputStream out=null;
        try{out=file.startWrite();out.write(j.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();file.finishWrite(out);}
        catch(Exception e){if(out!=null)file.failWrite(out);throw e;}
    }
    List<Hold> holds(){
        ArrayList<Hold> out=new ArrayList<>();File[] children=trash.listFiles();if(children==null)return out;
        for(File f:children)try{
            if(!f.getName().matches("[0-9a-fA-F-]{36}")||!f.isDirectory())continue;
            byte[] data=new AtomicFile(new File(f,"record.json")).readFully();
            if(data.length>32768)continue;
            JSONObject j=new JSONObject(new String(data,java.nio.charset.StandardCharsets.UTF_8));Uri t=Uri.parse(j.getString("tree"));
            if(!externalTree(t))continue;Account a=new Account(t);String id=j.getString("id"),parent=j.getString("parent"),name=j.getString("name");
            if(!WaMediaPolicy.immediate(a.root,parent,id,name)||!j.getString("hash").matches("[0-9a-f]{64}")||j.getLong("bytes")<0)continue;
            Entry e=new Entry(a,id,parent,name,j.getString("mime"),j.getLong("size"),j.getLong("modified"),0);
            Hold h=new Hold(f,e,new Digest(j.getString("hash"),j.getLong("bytes")),j.optBoolean("removed",false));
            if(h.payload.isFile()&&h.payload.length()==h.digest.size)out.add(h);
        }catch(Exception ignored){}
        out.sort(Comparator.comparing(x->x.e.name));return out;
    }
    private void requireDelete(Entry e)throws IOException{
        if(pinned(e))throw new IOException("Protected by never-delete list");
        Entry l=live(e,true);if(l.dir()||(l.flags&Document.FLAG_SUPPORTS_DELETE)==0)throw new IOException("Provider does not permit file deletion");
    }
    private void removeSource(Entry e,Digest backup,AtomicBoolean cancel)throws Exception{
        check(cancel);requireDelete(e);
        if(!backup.same(digest(e.uri(),cancel)))throw new IOException("Original changed since backup; not removed");
        check(cancel);requireDelete(e);
        if(!DocumentsContract.deleteDocument(resolver,e.uri()))throw new IOException("Android refused deletion");
        // A successful provider return is not sufficient if the source is still visible.
        if(findChild(e.account.tree,e.parent,e.name)!=null)throw new IOException("Provider still reports source filename exists");
    }
    private static final class RetainedBackup extends IOException {final long bytes;final boolean removed;RetainedBackup(Exception cause,long bytes,boolean removed){super(error(cause),cause);this.bytes=bytes;this.removed=removed;}}
    private Hold quarantine(Entry e,AtomicBoolean cancel,Progress progress)throws Exception{
        requireDelete(e);check(cancel);
        if(!trash.isDirectory()&&!trash.mkdirs())throw new IOException("Private trash unavailable");
        if(e.size>=0&&e.size>trash.getUsableSpace())throw new IOException("Not enough space for reversible backup");
        File folder=new File(trash,UUID.randomUUID().toString());
        if(!folder.mkdir())throw new IOException("Unable to reserve trash slot");
        File payload=new File(folder,"content");boolean recorded=false,sourceRemoved=false;Digest backup=null;
        try{
            progress.text("Backing up and verifying "+e.name);
            Digest d;
            try(FileOutputStream out=new FileOutputStream(payload)){d=sourceCopy(e,out,cancel);out.getFD().sync();}
            if(!d.same(digest(payload,cancel)))throw new IOException("Private backup verification failed");
            Hold h=new Hold(folder,e,d,false);journal(h);backup=d;recorded=true;
            removeSource(e,d,cancel);sourceRemoved=true;
            Hold removed=new Hold(folder,e,d,true);journal(removed);return removed;
        }catch(Exception e1){if(!recorded){payload.delete();new File(folder,"record.json").delete();folder.delete();}else throw new RetainedBackup(e1,backup.size,sourceRemoved);throw e1;}
    }
    Report clean(List<Entry> entries,AtomicBoolean cancel,Progress progress){
        Report r=new Report("Reversible WhatsApp cleanup",entries.size());int done=0;
        for(Entry e:entries){
            if(cancel.get()||done>=MAX_MUTATION){r.skip(e.name+": canceled or operation limit");continue;}done++;
            if(pinned(e)){r.skip(e.location()+": protected");continue;}
            try{Hold h=quarantine(e,cancel,progress);r.removed=WaMediaPolicy.plus(r.removed,h.digest.size);r.held=WaMediaPolicy.plus(r.held,h.digest.size);r.good(e.location());}
            catch(Exception x){if(x instanceof RetainedBackup){RetainedBackup h=(RetainedBackup)x;r.held=WaMediaPolicy.plus(r.held,h.bytes);if(h.removed)r.removed=WaMediaPolicy.plus(r.removed,h.bytes);r.fail(e.location()+": "+error(x)+"; verified backup retained in Trash");}else r.fail(e.location()+": "+error(x));}
        }return r;
    }
    private static boolean sameRoot(Uri tree,Uri u){
        try{return externalTree(tree)&&u!=null&&tree.getAuthority().equals(u.getAuthority())&&DocumentsContract.isTreeUri(u)&&
            DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getDocumentId(u)).equals(u);}catch(RuntimeException e){return false;}
    }
    private static String id(Uri u){return DocumentsContract.getDocumentId(u);}
    private String findChild(Uri tree,String directory,String name)throws IOException{
        try(Cursor k=resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree,directory),
                new String[]{Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(k==null)throw new IOException("Cannot list destination");
            String found=null;int count=0;
            while(k.moveToNext()){if(++count>MAX_ENTRIES)throw new IOException("Destination listing too large to prove safe name availability");
                if(name.equalsIgnoreCase(k.getString(1))){if(found!=null)throw new IOException("Ambiguous destination filename");found=k.getString(0);}}
            return found;
        }catch(RuntimeException e){throw new IOException("Destination unavailable",e);}
    }
    /** Strict non-overwriting native create. Refuse provider-renamed target. */
    private Uri create(Uri tree,String parent,String name,String mime)throws Exception{
        if(!granted(tree,true)||!WaMediaPolicy.safeName(name))throw new IOException("Destination is not writable or name invalid");
        if(findChild(tree,parent,name)!=null)throw new IOException("Destination name already exists: "+name);
        Uri u=DocumentsContract.createDocument(resolver,DocumentsContract.buildDocumentUriUsingTree(tree,parent),mime,name);
        if(!sameRoot(tree,u)||!id(u).equals(parent+"/"+name))throw new IOException("Provider returned an unexpected destination; no source removed");
        return u;
    }
    private Digest writeVerified(Uri target,InputStream in,AtomicBoolean cancel)throws Exception{
        Digest copy;try(InputStream from=in;OutputStream out=resolver.openOutputStream(target,"w")){
            if(out==null)throw new IOException("Cannot open destination");copy=stream(from,out,cancel);out.flush();
        }
        if(!copy.same(digest(target,cancel)))throw new IOException("Destination verification failed");
        return copy;
    }
    private void discardNew(Uri u){
        if(u!=null)try{DocumentsContract.deleteDocument(resolver,u);}catch(Exception ignored){}
    }
    private void discardHold(Hold h)throws IOException{
        if(!h.payload.delete())throw new IOException("Could not remove private backup");
        new File(h.folder,"record.json").delete();new File(h.folder,"record.json.bak").delete();h.folder.delete();
    }
    Report restore(List<Hold> list,AtomicBoolean cancel,Progress progress){
        Report r=new Report("Restore from temporary trash",list.size());
        for(Hold h:list){Uri target=null;
            try{
                check(cancel);
                if(!active(h.e.account,true)||!WaMediaPolicy.immediate(h.e.account.root,h.e.parent,h.e.id,h.e.name))throw new IOException("Re-authorize original media folder");
                if(!h.digest.same(digest(h.payload,cancel)))throw new IOException("Backup verification failed");
                // If a crash/failure left the original intact, preserve both in
                // Trash instead of overwriting or inaccurately claiming restore.
                if(findChild(h.e.account.tree,h.e.parent,h.e.name)!=null)throw new IOException("Original filename exists; not overwritten");
                progress.text("Restoring "+h.e.name);
                target=create(h.e.account.tree,h.e.parent,h.e.name,h.e.mime);
                if(!h.digest.same(writeVerified(target,new FileInputStream(h.payload),cancel)))throw new IOException("Restored data verification failed");
                target=null;discardHold(h);r.good(h.e.location());
            }catch(Exception x){discardNew(target);r.fail(h.e.location()+": "+error(x));}
        }return r;
    }
    Report emptyTrash(List<Hold> list,AtomicBoolean cancel){
        Report r=new Report("Permanent deletion of private trash backups",list.size());
        for(Hold h:list)try{check(cancel);long size=h.payload.length();discardHold(h);r.released=WaMediaPolicy.plus(r.released,size);r.good(h.e.name);}
        catch(Exception e){r.fail(h.e.name+": "+error(e));}
        return r;
    }
    private final Map<Uri,Integer> safetyGrants=new HashMap<>();
    synchronized void releaseSafety(Uri t){Integer flags=safetyGrants.remove(t);if(flags!=null)releaseNew(t,flags);}
    synchronized Uri destination(Intent i)throws IOException{
        Uri t=i==null?null:i.getData();if(!externalTree(t))throw new IOException("Choose a local device-storage folder, not a cloud provider.");
        List<String> roots=new ArrayList<>();for(Account a:accounts())roots.add(a.root);
        if(!WaMediaPolicy.safeDestination(DocumentsContract.getTreeDocumentId(t),roots))throw new IOException("Choose a separate safe folder such as Documents or Download; not WhatsApp media, backups or app containers.");
        int prior=grantFlags(t);try{take(t,i);if(!granted(t,true))throw new IOException("Destination read and write permission is required");safetyGrants.put(t,prior);return t;}catch(IOException|RuntimeException x){releaseNew(t,prior);throw x;}
    }
    Report transfer(List<Entry> entries,Uri dest,boolean move,AtomicBoolean cancel,Progress progress){
        Report r=new Report(move?"Move to safety (verified copy + reversible removal)":"Copy to safety",entries.size());String parent=DocumentsContract.getTreeDocumentId(dest);
        int n=0;for(Entry e:entries){Uri target=null;
            if(cancel.get()||n++>=MAX_MUTATION){r.skip(e.name+": canceled or operation limit");continue;}
            if(move&&pinned(e)){r.skip(e.location()+": protected");continue;}
            try{
                check(cancel);live(e,move);if(move)requireDelete(e);
                progress.text("Copying and verifying "+e.name);target=create(dest,parent,e.name,e.mime);
                Digest source=writeVerified(target,resolver.openInputStream(e.uri()),cancel);
                if(e.size>=0&&source.size!=e.size||!source.same(digest(e.uri(),cancel)))throw new IOException("Source changed during copy");
                live(e,false);target=null;r.held=WaMediaPolicy.plus(r.held,source.size);
                if(move){Hold h=quarantine(e,cancel,progress);r.removed=WaMediaPolicy.plus(r.removed,h.digest.size);r.held=WaMediaPolicy.plus(r.held,h.digest.size);}
                r.good(e.location());
            }catch(Exception x){discardNew(target);if(x instanceof RetainedBackup){RetainedBackup h=(RetainedBackup)x;r.held=WaMediaPolicy.plus(r.held,h.bytes);if(h.removed)r.removed=WaMediaPolicy.plus(r.removed,h.bytes);}r.fail(e.location()+": "+error(x)+"; any verified safety copy is retained");}
        }return r;
    }
    Report zip(List<Entry> entries,Uri dest,AtomicBoolean cancel,Progress progress){
        Report r=new Report("Local ZIP backup (originals untouched)",entries.size());
        if(entries.isEmpty()||entries.size()>MAX_MUTATION){r.fail("Select up to "+MAX_MUTATION+" files");return r;}
        Uri target=null;File temp=null;try{
            temp=File.createTempFile("wa-cleaner-zip-",".part",c.getCacheDir());
            Map<String,Digest> expected=new LinkedHashMap<>();int index=0;
            try(FileOutputStream file=new FileOutputStream(temp);ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(file))){
                for(Entry e:entries){
                    check(cancel);progress.text("Archiving "+(++index)+" of "+entries.size()+": "+e.name);
                    String name=String.format(Locale.ROOT,"%05d",index)+"/"+e.relative();
                    if(expected.containsKey(name)||!WaMediaPolicy.descendant(e.account.root,e.id))throw new IOException("Unsafe archive name");
                    z.putNextEntry(new ZipEntry(name));Digest d=sourceCopy(e,z,cancel);z.closeEntry();expected.put(name,d);
                }
                z.finish();z.flush();file.getFD().sync();
            }
            try(ZipInputStream z=new ZipInputStream(new FileInputStream(temp))){
                Set<String> seen=new HashSet<>();ZipEntry e;while((e=z.getNextEntry())!=null){check(cancel);Digest want=expected.get(e.getName());if(want==null||!seen.add(e.getName())||!want.same(stream(z,null,cancel)))throw new IOException("ZIP verification failed");z.closeEntry();}if(seen.size()!=expected.size())throw new IOException("Incomplete ZIP");
            }
            Digest local=digest(temp,cancel);String name="WhatsApp-media-"+System.currentTimeMillis()+".zip";
            target=create(dest,DocumentsContract.getTreeDocumentId(dest),name,"application/zip");
            if(!local.same(writeVerified(target,new FileInputStream(temp),cancel)))throw new IOException("ZIP copy verification failed");
            target=null;r.success=entries.size();r.held=local.size;r.details.add("OK · "+name+" · "+entries.size()+" entries · ZIP CRC and exact bytes verified. All original files retained.");
        }catch(Exception e){discardNew(target);r.fail("ZIP not completed: "+error(e));r.skipped=Math.max(0,entries.size()-1);}
        finally{if(temp!=null)temp.delete();}return r;
    }
    private boolean empty(Entry e,List<Hold> protectedHolds)throws IOException{
        if(!e.dir()||!active(e.account,true))return false;
        Entry l=live(e,true);
        if((l.flags&Document.FLAG_SUPPORTS_DELETE)==0)return false;
        // Preserve Media itself and category-level and reserved subdirectories.
        String rel=e.relative();if(!rel.contains("/")||e.name.equals("Sent")||e.name.equals("Private")||e.name.startsWith("."))return false;
        for(Hold h:protectedHolds)if(h.e.account.tree.equals(e.account.tree)&&(h.e.parent.equals(e.id)||h.e.parent.startsWith(e.id+"/")))return false;
        try(Cursor k=resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(e.account.tree,e.id),new String[]{Document.COLUMN_DOCUMENT_ID},null,null,null)){
            if(k==null)throw new IOException("Cannot verify emptiness");
            return !k.moveToFirst();
        }catch(RuntimeException x){throw new IOException("Cannot verify folder contents",x);}
    }
    List<Entry> emptyFolders(List<Entry> directories,AtomicBoolean cancel,Progress progress)throws Exception{
        List<Entry> result=new ArrayList<>();List<Hold> protectedHolds=holds();
        for(Entry e:directories){check(cancel);if(!pinned(e))try{if(empty(e,protectedHolds))result.add(e);}catch(IOException ignored){}}
        return result;
    }
    /** ExternalStorageProvider deleteDocument may delete a directory recursively.
     * Never use it for an empty-folder cleanup because another app could create
     * a file between the emptiness check and deletion. rmdir is atomic and
     * cannot delete a nonempty directory. SAF-only access may not allow it. */
    private void removeEmptyAtomically(Entry e)throws Exception{
        android.os.storage.StorageManager sm=(android.os.storage.StorageManager)c.getSystemService(Context.STORAGE_SERVICE);
        if(Build.VERSION.SDK_INT<30||sm==null)throw new IOException("Safe nonrecursive folder removal unavailable; use WhatsApp storage settings");
        String volume=e.id.substring(0,e.id.indexOf(':'));File volumeDir=null;
        for(android.os.storage.StorageVolume v:sm.getStorageVolumes()){
            if(("primary".equals(volume)&&v.isPrimary())||(v.getUuid()!=null&&v.getUuid().equalsIgnoreCase(volume))){if(android.os.Environment.MEDIA_MOUNTED.equals(v.getState()))volumeDir=v.getDirectory();break;}
        }
        if(volumeDir==null)throw new IOException("Storage volume not writable");
        File canonicalVolume=volumeDir.getCanonicalFile();
        File basePath=new File(canonicalVolume,e.account.root.substring(e.account.root.indexOf(':')+1));
        File selectedPath=new File(canonicalVolume,e.id.substring(e.id.indexOf(':')+1));
        File base=basePath.getCanonicalFile(),path=selectedPath.getCanonicalFile();
        if(!base.equals(basePath)||!path.equals(selectedPath)||!path.getPath().equals(base.getPath()+"/"+e.relative())||!path.isDirectory())throw new IOException("Direct safe folder access unavailable or symbolic path refused");
        java.lang.Process command=new ProcessBuilder("/system/bin/rmdir",path.getPath()).redirectErrorStream(true).start();
        try{if(!command.waitFor(5,java.util.concurrent.TimeUnit.SECONDS)||command.exitValue()!=0)throw new IOException("Android blocked atomic empty-folder removal or the folder is no longer empty; nothing recursively deleted");}finally{command.destroy();}
    }
    Report cleanFolders(List<Entry> directories,AtomicBoolean cancel){
        Report r=new Report("Empty media folders",directories.size());List<Hold> protectedHolds=holds();for(Entry e:directories)try{
            check(cancel);if(pinned(e)||!empty(e,protectedHolds)){r.skip(e.location()+": not confirmed empty or protected");continue;}
            removeEmptyAtomically(e);
            r.good(e.location());
        }catch(Exception x){r.fail(e.location()+": "+error(x));}return r;
    }
}
