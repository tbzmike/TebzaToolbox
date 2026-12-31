package za.co.tebza.toolbox;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.util.UUID;

/** Explicit share/copy only. Private random URI, read-only, expires after 5 minutes. */
public final class SmartSelectProvider extends ContentProvider {
 private static final long TTL=5*60*1000;
 static File directory(Context c){return new File(c.getCacheDir(),"smart-select-share");}
 static void cleanup(Context c){
  File[] files=directory(c).listFiles();if(files!=null)for(File f:files)if(System.currentTimeMillis()-f.lastModified()>TTL)f.delete();
 }
 static Uri create(Context c,byte[] bytes)throws Exception{
  cleanup(c);File dir=directory(c);if(!dir.isDirectory()&&!dir.mkdirs())throw new FileNotFoundException("No private cache");
  String name=UUID.randomUUID()+".png";File f=new File(dir,name);
  try(FileOutputStream o=new FileOutputStream(f)){o.write(bytes);}catch(Exception e){f.delete();throw e;}
  new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->f.delete(),TTL);
  return new Uri.Builder().scheme("content").authority(c.getPackageName()+".smartselect").appendPath(name).build();
 }
 static void discard(Context c,Uri uri){
  if(uri!=null&&uri.getPathSegments().size()==1){String n=uri.getLastPathSegment();if(n!=null&&n.matches("[0-9a-f-]{36}\\.png"))new File(directory(c),n).delete();}
 }
 private File file(Uri uri)throws FileNotFoundException{
  if(uri.getPathSegments().size()!=1)throw new FileNotFoundException();
  String n=uri.getLastPathSegment();
  if(n==null||!n.matches("[0-9a-f-]{36}\\.png"))throw new FileNotFoundException();
  File f=new File(directory(getContext()),n);
  if(!f.isFile()||System.currentTimeMillis()-f.lastModified()>TTL){f.delete();throw new FileNotFoundException("Selection expired");}
  return f;
 }
 @Override public boolean onCreate(){cleanup(getContext());return true;}
 @Override public String getType(Uri uri){return "image/png";}
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  if(!"r".equals(mode))throw new FileNotFoundException("Read only");
  return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY);
 }
 @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
  try{File f=file(uri);String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
   Object[] vals=new Object[cols.length];for(int i=0;i<cols.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))vals[i]="SmartSelect.png";if(OpenableColumns.SIZE.equals(cols[i]))vals[i]=f.length();}
   MatrixCursor cursor=new MatrixCursor(cols);cursor.addRow(vals);return cursor;
  }catch(Exception e){return null;}
 }
 @Override public Uri insert(Uri u,ContentValues v){throw new SecurityException("Read only");}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new SecurityException("Read only");}
 @Override public int delete(Uri u,String s,String[] a){throw new SecurityException("Read only");}
}
