package com.amni.drive.launcher;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;
import android.view.Surface;
public final class TileSurfaceProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        int uid = Binder.getCallingUid();
        if (uid != 2000 && uid != 0 && uid != Process.myUid()) return null;
        if ("auth".equals(method)) { Bundle b = new Bundle(); b.putString("token", CarApps.authToken()); return b; }
        if (!"surface".equals(method) || arg == null) return null;
        Surface s = CarApps.offered(arg);
        if (s == null) return null;
        Bundle b = new Bundle();
        b.putParcelable("surface", s);
        return b;
    }
}
