package za.co.tebza.toolbox;

import java.util.*;
import java.util.regex.Pattern;

/** Lexical checks for Android's trusted ExternalStorageProvider document IDs.
 * An opaque custom provider cannot prove a WhatsApp media boundary. */
final class WaMediaPolicy {
    static final String AUTHORITY="com.android.externalstorage.documents";
    private static final Pattern VOLUME=Pattern.compile("[A-Za-z0-9_-]{1,80}");
    private WaMediaPolicy(){}
    static String[] parts(String id){
        if(id==null||id.length()>4096||id.indexOf('\\')>=0||id.indexOf('\0')>=0)return null;
        int at=id.indexOf(':');
        if(at<=0||id.indexOf(':',at+1)>=0||!VOLUME.matcher(id.substring(0,at)).matches())return null;
        String path=id.substring(at+1);
        if(path.isEmpty())return new String[0];
        String[] parts=path.split("/",-1);
        for(String a:parts)if(a.isEmpty()||a.equals(".")||a.equals("..")||a.length()>255||a.indexOf('\n')>=0||a.indexOf('\r')>=0)return null;
        return parts;
    }
    static boolean blocked(String p){
        if(p==null)return true;
        String n=p.toLowerCase(Locale.ROOT);
        return n.equals("databases")||n.equals("backups")||n.equals("backup")||n.equals("database")||
                n.equals("data")||n.equals("obb")||n.endsWith(".db")||n.endsWith(".sqlite")||n.endsWith(".sqlite3")||
                n.matches(".*\\.crypt[0-9]*")||n.contains("msgstore")||n.contains("wa.db")||n.startsWith(".nomedia")||
                n.equals("shared_prefs")||n.equals("credentials")||n.equals("key");
    }
    static String accountKind(String id){
        String[] p=parts(id);
        if(p==null||p.length<2||!p[p.length-1].equals("Media"))return null;
        for(String part:p)if(blocked(part))return null;
        String app=p[p.length-2];
        if(!app.equals("WhatsApp")&&!app.equals("WhatsApp Business"))return null;
        // The known modern and legacy roots are labeled accurately. Unknown
        // package/directory layouts are never inferred as a particular clone.
        String kind=app.equals("WhatsApp")?"WhatsApp":"WhatsApp Business";
        if(p.length==2)return kind+" · legacy";
        if(p.length==5&&p[0].equals("Android")&&p[1].equals("media")&&
                p[2].equals(app.equals("WhatsApp")?"com.whatsapp":"com.whatsapp.w4b"))return kind;
        return kind+" · selected second/clone folder";
    }
    static boolean validRoot(String id){return accountKind(id)!=null;}
    static boolean descendant(String root,String id){
        if(!validRoot(root)||parts(id)==null||!id.startsWith(root+"/"))return false;
        String suffix=id.substring(root.length()+1);
        for(String part:suffix.split("/"))if(blocked(part))return false;
        return true;
    }
    static boolean immediate(String root,String parent,String id,String display){
        if(!descendant(root,id)||(!root.equals(parent)&&!descendant(root,parent))||!safeName(display))return false;
        return id.equals(parent+"/"+display);
    }
    static boolean safeName(String n){
        return n!=null&&!n.isEmpty()&&n.length()<=255&&!n.equals(".")&&!n.equals("..")&&
            n.indexOf('/')<0&&n.indexOf('\\')<0&&n.indexOf(':')<0&&n.indexOf('\0')<0&&n.indexOf('\n')<0&&n.indexOf('\r')<0;
    }
    static boolean sent(String root,String id){
        if(!descendant(root,id))return false;
        String[] relative=id.substring(root.length()+1).split("/");
        // WhatsApp's actual Sent media subfolder. Never infer from filename.
        for(int i=0;i<relative.length-1;i++)if(relative[i].equals("Sent"))return true;
        return false;
    }
    /** Received is a conservative folder-layout inference, never chat metadata.
     * Unknown/cloned file layouts and private/status/other paths remain "All" only. */
    static boolean received(String root,String id){
        if(!descendant(root,id)||sent(root,id))return false;
        String[] rel=id.substring(root.length()+1).split("/");
        if(rel.length<2)return false;
        for(int n=0;n<rel.length-1;n++)if(rel[n].startsWith(".")||rel[n].equals("Private")||rel[n].equals("Statuses"))return false;
        return Arrays.asList("WhatsApp Images","WhatsApp Video","WhatsApp Audio","WhatsApp Voice Notes",
                "WhatsApp Documents","WhatsApp Animated Gifs","WhatsApp Stickers","WhatsApp Business Images",
                "WhatsApp Business Video","WhatsApp Business Audio","WhatsApp Business Voice Notes",
                "WhatsApp Business Documents","WhatsApp Business Animated Gifs","WhatsApp Business Stickers").contains(rel[0]);
    }
    static boolean safeDestination(String id,Collection<String> roots){
        String[] p=parts(id);
        if(p==null||p.length==0)return false;
        for(String part:p)if(blocked(part))return false;
        for(String root:roots)if(id.equals(root)||id.startsWith(root+"/")||root.startsWith(id+"/"))return false;
        // Never create the backup inside any Android/media app container,
        // or in an unselected WhatsApp/Business media tree elsewhere.
        for(int i=0;i<p.length-1;i++)if(p[i].equals("Android")&&p[i+1].equals("media")||
                  (p[i].equals("WhatsApp")||p[i].equals("WhatsApp Business"))&&p[i+1].equals("Media"))return false;
        return true;
    }
    static long plus(long a,long b){return a<0||b<0||Long.MAX_VALUE-a<b?Long.MAX_VALUE:a+b;}
    static final class Candidate{
        final String key; final long time; final boolean pinned;
        Candidate(String key,long time,boolean pinned){this.key=key;this.time=time;this.pinned=pinned;}
    }
    /** Only groups already independently SHA-256 verified may be passed here.
     * Unknown timestamps prevent an honest oldest determination. Ties keep all
     * oldest copies; pinned copies always remain. */
    static Set<String> laterDuplicates(List<Candidate> equal){
        Set<String> result=new LinkedHashSet<>();long oldest=Long.MAX_VALUE;
        if(equal.size()<2)return result;
        for(Candidate c:equal){if(c.time<=0)return result;oldest=Math.min(oldest,c.time);}
        for(Candidate c:equal)if(c.time>oldest&&!c.pinned)result.add(c.key);
        return result;
    }
}
