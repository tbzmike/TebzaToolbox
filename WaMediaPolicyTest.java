package za.co.tebza.toolbox;
import java.util.*;
public final class WaMediaPolicyTest {
 static void ok(boolean x){if(!x)throw new AssertionError();}
 public static void main(String[] a){
  String root="primary:Android/media/com.whatsapp/WhatsApp/Media";
  ok(WaMediaPolicy.validRoot(root));ok(WaMediaPolicy.validRoot("ABCD-1234:Android/media/com.whatsapp.w4b/WhatsApp Business/Media"));
  ok(WaMediaPolicy.validRoot("primary:WhatsApp/Media"));ok(WaMediaPolicy.validRoot("primary:Second/WhatsApp/Media"));
  ok(!WaMediaPolicy.validRoot("primary:Android/data/com.whatsapp/WhatsApp/Media"));
  ok(!WaMediaPolicy.validRoot("primary:WhatsApp/Databases"));ok(!WaMediaPolicy.validRoot("primary:WA/../WhatsApp/Media"));
  ok(WaMediaPolicy.immediate(root,root,root+"/WhatsApp Images","WhatsApp Images"));
  ok(!WaMediaPolicy.immediate(root,root,root+"/another/file.jpg","file.jpg"));
  ok(!WaMediaPolicy.descendant(root,root+"/Backups/msgstore.db.crypt14"));
  ok(!WaMediaPolicy.descendant(root,root+"/Images/../Databases/a.jpg"));
  ok(!WaMediaPolicy.descendant(root,root+"-fake/a.jpg"));
  ok(WaMediaPolicy.sent(root,root+"/WhatsApp Images/Sent/photo.jpg"));ok(!WaMediaPolicy.sent(root,root+"/WhatsApp Images/sent_photo.jpg"));
  ok(WaMediaPolicy.received(root,root+"/WhatsApp Images/photo.jpg"));
  ok(!WaMediaPolicy.received(root,root+"/WhatsApp Images/Sent/photo.jpg"));
  ok(!WaMediaPolicy.received(root,root+"/Arbitrary/photo.jpg"));
  ok(WaMediaPolicy.safeDestination("primary:Download/Archive",Arrays.asList(root)));
  ok(!WaMediaPolicy.safeDestination(root+"/Saved",Arrays.asList(root)));
  ok(!WaMediaPolicy.safeDestination("primary:Android/media",Arrays.asList(root)));
  List<WaMediaPolicy.Candidate> list=Arrays.asList(new WaMediaPolicy.Candidate("old",1,false),new WaMediaPolicy.Candidate("tied",1,false),new WaMediaPolicy.Candidate("later",2,false),new WaMediaPolicy.Candidate("pin",3,true));
  ok(WaMediaPolicy.laterDuplicates(list).equals(Collections.singleton("later")));
  ok(WaMediaPolicy.laterDuplicates(Arrays.asList(new WaMediaPolicy.Candidate("unknown",0,false),new WaMediaPolicy.Candidate("later",2,false))).isEmpty());
  System.out.println("PASS: exact media boundaries, account labels, verified Sent scope, destination containment, duplicate oldest/ties/pins/unknown timestamps.");
 }
}
