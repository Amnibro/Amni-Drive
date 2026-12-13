package com.amni.drive;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
public final class ApkFileProvider extends ContentProvider {
    public static Uri uriForFile(Context ctx, File file) {
        Context app = ctx.getApplicationContext();
        String path = file.getAbsolutePath();
        File otaDir = new File(app.getCacheDir(), "ota");
        File crashDir = new File(app.getFilesDir(), "crash_reports");
        String auth = app.getPackageName() + ".fileprovider";
        if (path.startsWith(otaDir.getAbsolutePath())) {
            String rel = path.substring(otaDir.getAbsolutePath().length());
            return new Uri.Builder().scheme("content").authority(auth).path("/ota_apks" + (rel.startsWith("/") ? rel : "/" + rel)).build();
        }
        String rel = path.startsWith(crashDir.getAbsolutePath()) ? path.substring(crashDir.getAbsolutePath().length()) : "/" + file.getName();
        return new Uri.Builder().scheme("content").authority(auth).path("/crash_reports" + (rel.startsWith("/") ? rel : "/" + rel)).build();
    }
    private File resolve(Uri uri) throws FileNotFoundException {
        Context ctx = getContext();
        if (ctx == null || uri == null) throw new FileNotFoundException("no context");
        String p = uri.getPath();
        if (p == null) throw new FileNotFoundException("no path");
        File root;
        String rel;
        if (p.startsWith("/ota_apks/")) {
            root = new File(ctx.getCacheDir(), "ota");
            rel = p.substring("/ota_apks/".length());
        } else if (p.startsWith("/crash_reports/")) {
            root = new File(ctx.getFilesDir(), "crash_reports");
            rel = p.substring("/crash_reports/".length());
        } else {
            throw new FileNotFoundException("bad root: " + p);
        }
        try {
            File f = new File(root, rel).getCanonicalFile();
            if (!f.getPath().startsWith(root.getCanonicalPath())) throw new FileNotFoundException("traversal");
            return f;
        } catch (FileNotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new FileNotFoundException(e.getMessage());
        }
    }
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] proj, String sel, String[] selArgs, String sort) {
        try {
            File f = resolve(uri);
            String[] cols = proj != null ? proj : new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE };
            Object[] vals = new Object[cols.length];
            for (int i = 0; i < cols.length; i++) {
                vals[i] = OpenableColumns.DISPLAY_NAME.equals(cols[i]) ? f.getName() : OpenableColumns.SIZE.equals(cols[i]) ? f.length() : null;
            }
            MatrixCursor mc = new MatrixCursor(cols, 1);
            mc.addRow(vals);
            return mc;
        } catch (Exception e) {
            return new MatrixCursor(new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE }, 0);
        }
    }
    @Override public String getType(Uri uri) {
        String p = uri != null ? uri.getPath() : "";
        return p != null && p.endsWith(".apk") ? "application/vnd.android.package-archive" : "text/plain";
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String sel, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String sel, String[] args) { return 0; }
}
