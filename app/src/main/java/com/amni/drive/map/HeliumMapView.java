package com.amni.drive.map;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.location.Location;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.View;
import com.amni.drive.Bg;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
public final class HeliumMapView extends View {
    public BiPredicate<Float, Float> passThroughHit;
    private final TileStore tileStore;
    private volatile boolean destroyed = false;
    private final ColorMatrixColorFilter darkFilter = new ColorMatrixColorFilter(new ColorMatrix(new float[] {
        -0.88f, 0f, 0f, 0f, 232f, 0f, -0.84f, 0f, 0f, 228f, 0f, 0f, -0.78f, 0f, 234f, 0f, 0f, 0f, 1f, 0f
    }));
    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path clipPath = new Path();
    private final Paint routePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint puckFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint puckRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final LruCache<String, Bitmap> cache = new LruCache<>(255);
    private final Set<String> inflight = Collections.synchronizedSet(new HashSet<>());
    private double centerLat = 33.7490, centerLon = -84.3880;
    private int zoom = 15, basemap = 0;
    private boolean followGps = true, dragging = false;
    private Double userLat, userLon;
    private float userBearing = 0f, lastX = 0f, lastY = 0f;
    private List<RoutePoint> routePts = Collections.emptyList();
    private final RectF btnZoomIn = new RectF(), btnZoomOut = new RectF(), btnCenter = new RectF();
    public HeliumMapView(Context context, TileStore tileStore) {
        super(context);
        this.tileStore = tileStore;
        routePaint.setStyle(Paint.Style.STROKE); routePaint.setStrokeWidth(10f); routePaint.setStrokeCap(Paint.Cap.ROUND); routePaint.setStrokeJoin(Paint.Join.ROUND); routePaint.setColor(0xFF00E5FF);
        puckFill.setStyle(Paint.Style.FILL); puckFill.setColor(0xFF00FF9D);
        puckRing.setStyle(Paint.Style.STROKE); puckRing.setStrokeWidth(4f); puckRing.setColor(0xFFFFFFFF);
        badgePaint.setStyle(Paint.Style.FILL); badgePaint.setColor(0xCC10141B);
        textPaint.setColor(0xFFFFFFFF); textPaint.setTextSize(30f); textPaint.setFakeBoldText(true); textPaint.setTextAlign(Paint.Align.CENTER);
    }
    public void setBasemap(int mode, boolean isLight) {
        int eff = mode == 1 ? 1 : mode == 2 ? 2 : mode == 0 ? 0 : (isLight ? 1 : 0);
        if (eff != basemap) { basemap = eff; cache.evictAll(); inflight.clear(); invalidate(); }
    }
    public void setAccent(int argb) { routePaint.setColor(argb); puckFill.setColor(argb); invalidate(); }
    public void setLocation(Location loc) {
        if (loc == null) return;
        userLat = loc.getLatitude(); userLon = loc.getLongitude();
        if (loc.hasBearing()) userBearing = loc.getBearing();
        if (followGps) { centerLat = loc.getLatitude(); centerLon = loc.getLongitude(); }
        invalidate();
    }
    public void setRoute(List<RoutePoint> pts) { routePts = pts != null ? pts : Collections.emptyList(); invalidate(); }
    public void destroy() { destroyed = true; cache.evictAll(); inflight.clear(); }
    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        canvas.save();
        clipPath.reset();
        clipPath.addRoundRect(0f, 0f, w, h, 28f, 28f, Path.Direction.CW);
        canvas.clipPath(clipPath);
        canvas.drawColor(basemap == 1 ? 0xFFEAECEF : 0xFF0E131A);
        tilePaint.setColorFilter(basemap == 0 ? darkFilter : null);
        float tilePx = 256f;
        double cxTile = GeoMath.lonToTileX(centerLon, zoom), cyTile = GeoMath.latToTileY(centerLat, zoom);
        int maxT = 1 << zoom;
        int minTx = (int) Math.floor(cxTile - w / (2.0 * tilePx)) - 1;
        int maxTx = (int) Math.floor(cxTile + w / (2.0 * tilePx)) + 1;
        int minTy = Math.max(0, (int) Math.floor(cyTile - h / (2.0 * tilePx)) - 1);
        int maxTy = Math.min(maxT - 1, (int) Math.floor(cyTile + h / (2.0 * tilePx)) + 1);
        int curBm = basemap, curZ = zoom;
        for (int tx = minTx; tx <= maxTx; tx++) {
            int wx = ((tx % maxT) + maxT) % maxT;
            for (int ty = minTy; ty <= maxTy; ty++) {
                String key = curBm + "_" + curZ + "_" + wx + "_" + ty;
                Bitmap bmp = cache.get(key);
                float left = (float) (w * 0.5 + (tx - cxTile) * tilePx);
                float top = (float) (h * 0.5 + (ty - cyTile) * tilePx);
                if (bmp != null && !bmp.isRecycled()) canvas.drawBitmap(bmp, null, new RectF(left, top, left + tilePx, top + tilePx), tilePaint);
                else if (inflight.add(key)) {
                    int fwx = wx, fty = ty;
                    Bg.io(() -> {
                        Bitmap loaded = tileStore.tileSync(curBm, curZ, fwx, fty);
                        inflight.remove(key);
                        if (loaded != null && !destroyed) { cache.put(key, loaded); postInvalidate(); }
                    });
                }
            }
        }
        if (routePts.size() >= 2) {
            Path path = new Path();
            for (int i = 0; i < routePts.size(); i++) {
                RoutePoint pt = routePts.get(i);
                float sx = (float) (w * 0.5 + (GeoMath.lonToTileX(pt.lon, zoom) - cxTile) * tilePx);
                float sy = (float) (h * 0.5 + (GeoMath.latToTileY(pt.lat, zoom) - cyTile) * tilePx);
                if (i == 0) path.moveTo(sx, sy); else path.lineTo(sx, sy);
            }
            canvas.drawPath(path, routePaint);
        }
        if (userLat != null && userLon != null) {
            float ux = (float) (w * 0.5 + (GeoMath.lonToTileX(userLon, zoom) - cxTile) * tilePx);
            float uy = (float) (h * 0.5 + (GeoMath.latToTileY(userLat, zoom) - cyTile) * tilePx);
            canvas.save();
            canvas.translate(ux, uy);
            canvas.rotate(userBearing);
            Path tri = new Path();
            tri.moveTo(0f, -20f); tri.lineTo(14f, 14f); tri.lineTo(0f, 7f); tri.lineTo(-14f, 14f); tri.close();
            canvas.drawPath(tri, puckFill);
            canvas.drawPath(tri, puckRing);
            canvas.restore();
        }
        float sz = Math.max(44f, Math.min(64f, Math.max(200, Math.min(800, Math.min(w, h))) * 0.085f));
        float pad = 16f, rx = w - pad - sz;
        btnZoomIn.set(rx, pad, rx + sz, pad + sz);
        btnZoomOut.set(rx, pad + sz + 8f, rx + sz, pad + sz * 2f + 8f);
        btnCenter.set(rx, pad + (sz + 8f) * 2f, rx + sz, pad + sz * 3f + 16f);
        textPaint.setTextSize(sz * 0.50f);
        RectF[] rects = { btnZoomIn, btnZoomOut, btnCenter };
        String[] labels = { "+", "-", "C" };
        for (int i = 0; i < 3; i++) {
            canvas.drawRoundRect(rects[i], 12f, 12f, badgePaint);
            canvas.drawText(labels[i], rects[i].centerX(), rects[i].centerY() + textPaint.getTextSize() * 0.35f, textPaint);
        }
        canvas.restore();
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        int act = event.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            if (!btnZoomIn.contains(event.getX(), event.getY()) && !btnZoomOut.contains(event.getX(), event.getY()) && !btnCenter.contains(event.getX(), event.getY()) && passThroughHit != null && passThroughHit.test(getLeft() + event.getX(), getTop() + event.getY())) return false;
            lastX = event.getX(); lastY = event.getY(); dragging = false; return true;
        } else if (act == MotionEvent.ACTION_MOVE) {
            float dx = event.getX() - lastX, dy = event.getY() - lastY;
            if (dragging || Math.hypot(dx, dy) > 10.0) {
                dragging = true; followGps = false;
                double tx = GeoMath.lonToTileX(centerLon, zoom) - dx / 256.0;
                double ty = GeoMath.latToTileY(centerLat, zoom) - dy / 256.0;
                centerLon = Math.max(-180.0, Math.min(180.0, GeoMath.tileXToLon(tx, zoom)));
                centerLat = Math.max(-85.0, Math.min(85.0, GeoMath.tileYToLat(ty, zoom)));
                lastX = event.getX(); lastY = event.getY(); invalidate();
            }
            return true;
        } else if (act == MotionEvent.ACTION_UP) {
            if (!dragging) {
                if (btnZoomIn.contains(event.getX(), event.getY())) { zoom = Math.min(19, zoom + 1); invalidate(); }
                else if (btnZoomOut.contains(event.getX(), event.getY())) { zoom = Math.max(3, zoom - 1); invalidate(); }
                else if (btnCenter.contains(event.getX(), event.getY())) { followGps = true; if (userLat != null) centerLat = userLat; if (userLon != null) centerLon = userLon; invalidate(); }
            }
            dragging = false; return true;
        } else if (act == MotionEvent.ACTION_CANCEL) { dragging = false; return true; }
        return super.onTouchEvent(event);
    }
}
