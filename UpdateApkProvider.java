package za.co.tebza.toolbox;
import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
/** Grant only the verified current APK to Android's installer. No arbitrary file access. */
public final class UpdateApkProvider extends ContentProvider{
 @Override public boolean onCreate(){return true;}
 static Uri uri(Context c){ReleaseMetadata.Asset a=UpdateDownload.current(c);return Uri.parse("content://"+c.getPackageName()+".updateapk/"+(a==null?"unavailable":a.version)+".apk");}
 File file(Uri u)throws FileNotFoundException{
  Context c=getContext();if(c==null||!uri(c).equals(u)||!"ready".equals(UpdateDownload.state(c)))throw new FileNotFoundException();
  ReleaseMetadata.Asset a=UpdateDownload.current(c);if(a==null||!ReleasePolicy.isNewer(UpdateWatch.installed(c),a.version))throw new FileNotFoundException();
  File f=UpdateDownload.ready(c,a);if(f.length()!=a.size)throw new FileNotFoundException();return f;
 }
 @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{if(!"r".equals(mode))throw new FileNotFoundException();return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);}
 @Override public String getType(Uri u){return "application/vnd.android.package-archive";}
 @Override public Cursor query(Uri u,String[] projection,String s,String[] args,String sort){
  try{File f=file(u);String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;MatrixCursor cur=new MatrixCursor(cols);Object[] row=new Object[cols.length];for(int i=0;i<cols.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]=f.getName();else if(OpenableColumns.SIZE.equals(cols[i]))row[i]=f.length();}cur.addRow(row);return cur;}catch(FileNotFoundException e){return null;}
 }
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
