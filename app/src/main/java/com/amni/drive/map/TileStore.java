package com.amni.drive.map;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import com.amni.drive.Bg;
import com.amni.drive.helium.HeliumCore;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
public final class TileStore {
    private final LruCache<String, Bitmap> mem = new LruCache<>(255);
    private final File dir;
    public TileStore(Context context) {
        this.dir = new File(context.getCacheDir(), "tiles");
        this.dir.mkdirs();
    }
    public void prefetchAsync(int basemap, double lat, double lon, BiConsumer<Integer, Integer> onProgress) {
        Bg.io(() -> {
            int[][] zr = { { 11, 1 }, { 12, 2 }, { 13, 3 }, { 14, 4 }, { 15, 5 }, { 16, 5 } };
            List<int[]> plan = new ArrayList<>();
            for (int[] pair : zr) {
                int z = pair[0], r = pair[1];
                int cx = (int) GeoMath.lonToTileX(lon, z), cy = (int) GeoMath.latToTileY(lat, z);
                for (int x = cx - r; x <= cx + r; x++) for (int y = cy - r; y <= cy + r; y++) plan.add(new int[] { z, x, y });
            }
            int done = 0;
            for (int[] t : plan) {
                tileSync(basemap, t[0], t[1], t[2]);
                done++;
                if (onProgress != null) onProgress.accept(done, plan.size());
            }
        });
    }
    public Bitmap tileSync(int basemap, int z, int x, int y) {
        String key = HeliumCore.tileCacheName(basemap, z, x, y);
        if (key == null || key.isEmpty()) key = "osm2_" + (basemap == 2 ? 2 : 0) + "_" + z + "_" + x + "_" + y + ".png";
        Bitmap cached = mem.get(key);
        if (cached != null) return cached;
        File f = new File(dir, key);
        if (f.exists()) {
            try {
                Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (b != null) { mem.put(key, b); return b; }
            } catch (Throwable ignored) {}
        }
        String url = HeliumCore.tileUrl(basemap, z, x, y);
        if (url == null || url.isEmpty()) url = basemap == 2 ? "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/" + z + "/" + y + "/" + x : "https://tile.openstreetmap.org/" + z + "/" + x + "/" + y + ".png";
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestProperty("User-Agent", "Amni-Drive/3.0 (https://amni-scient.com)");
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            Bitmap bmp;
            try (InputStream in = c.getInputStream()) { bmp = BitmapFactory.decodeStream(in); }
            if (bmp != null) {
                mem.put(key, bmp);
                try (FileOutputStream o = new FileOutputStream(f)) { bmp.compress(Bitmap.CompressFormat.PNG, 90, o); } catch (Throwable ignored) {}
            }
            return bmp;
        } catch (Throwable ignored) { return null; }
    }
}
