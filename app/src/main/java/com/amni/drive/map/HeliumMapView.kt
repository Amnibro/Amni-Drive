package com.amni.drive.map
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.location.Location
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
class TileStore(context: Context) {
    private val mem = LruCache<String, Bitmap>(255)
    private val dir = File(context.cacheDir, "tiles").apply { mkdirs() }
    suspend fun prefetch(basemap: Int, lat: Double, lon: Double, onProgress: (Int, Int) -> Unit) = withContext(Dispatchers.IO) {
        val plan = mutableListOf<Triple<Int, Int, Int>>()
        listOf(11 to 1, 12 to 2, 13 to 3, 14 to 4, 15 to 5, 16 to 5).forEach { (z, r) ->
            val cx = GeoMath.lonToTileX(lon, z).toInt()
            val cy = GeoMath.latToTileY(lat, z).toInt()
            for (x in cx - r..cx + r) for (y in cy - r..cy + r) plan.add(Triple(z, x, y))
        }
        var done = 0
        plan.forEach { (z, x, y) -> tile(basemap, z, x, y); done++; onProgress(done, plan.size) }
    }
    suspend fun tile(basemap: Int, z: Int, x: Int, y: Int): Bitmap? = withContext(Dispatchers.IO) {
        val src = if (basemap == 2) 2 else 0
        val key = "osm2_${src}_${z}_${x}_$y"
        mem.get(key)?.let { return@withContext it }
        val f = File(dir, "$key.png")
        if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()?.let { mem.put(key, it); return@withContext it }
        val url = when (basemap) {
            2 -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
            else -> "https://tile.openstreetmap.org/$z/$x/$y.png"
        }
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.setRequestProperty("User-Agent", "Amni-Drive/2.0 (https://amni-scient.com)")
            c.connectTimeout = 8000
            c.readTimeout = 8000
            val bmp = c.inputStream.use { BitmapFactory.decodeStream(it) }
            if (bmp != null) { mem.put(key, bmp); runCatching { f.outputStream().use { o -> bmp.compress(Bitmap.CompressFormat.PNG, 90, o) } } }
            bmp
        }.getOrNull()
    }
}
data class MapCamera(val lat: Double, val lon: Double, val zoom: Double = 15.0, val northUp: Boolean = false, val tilt: Boolean = true)
data class RoutePoint(val lat: Double, val lon: Double)
class HeliumMapView(context: Context, private val tileStore: TileStore) : View(context) {
    var passThroughHit: ((Float, Float) -> Boolean)? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val darkFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
        -0.88f, 0f, 0f, 0f, 232f,
        0f, -0.84f, 0f, 0f, 228f,
        0f, 0f, -0.78f, 0f, 234f,
        0f, 0f, 0f, 1f, 0f
    )))
    private val tilePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val clipPath = Path()
    private val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 10f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = 0xFF00E5FF.toInt() }
    private val puckFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0xFF00FF9D.toInt() }
    private val puckRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = 0xFFFFFFFF.toInt() }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0xCC10141B.toInt() }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 30f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
    private val cache = LruCache<String, Bitmap>(255)
    private val inflight = HashSet<String>()
    private var centerLat = 33.7490
    private var centerLon = -84.3880
    private var zoom = 15
    private var basemap = 0
    private var followGps = true
    private var userLat: Double? = null
    private var userLon: Double? = null
    private var userBearing = 0f
    private var routePts: List<RoutePoint> = emptyList()
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false
    private val btnZoomIn = RectF()
    private val btnZoomOut = RectF()
    private val btnCenter = RectF()
    fun setBasemap(mode: Int, isLight: Boolean) {
        val eff = when (mode) { 1 -> 1; 2 -> 2; 0 -> 0; else -> if (isLight) 1 else 0 }
        if (eff != basemap) { basemap = eff; cache.evictAll(); inflight.clear(); invalidate() }
    }
    fun setAccent(argb: Int) { routePaint.color = argb; puckFill.color = argb; invalidate() }
    fun setLocation(loc: Location?) {
        if (loc == null) return
        userLat = loc.latitude
        userLon = loc.longitude
        if (loc.hasBearing()) userBearing = loc.bearing
        if (followGps) { centerLat = loc.latitude; centerLon = loc.longitude }
        invalidate()
    }
    fun setRoute(pts: List<RoutePoint>) { routePts = pts; invalidate() }
    fun destroy() { scope.cancel(); cache.evictAll(); inflight.clear() }
    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 28f, 28f, Path.Direction.CW)
        canvas.clipPath(clipPath)
        canvas.drawColor(if (basemap == 1) 0xFFEAECEF.toInt() else 0xFF0E131A.toInt())
        tilePaint.colorFilter = if (basemap == 0) darkFilter else null
        val tilePx = 256f
        val cxTile = GeoMath.lonToTileX(centerLon, zoom)
        val cyTile = GeoMath.latToTileY(centerLat, zoom)
        val maxT = 1 shl zoom
        val minTx = floor(cxTile - w / (2.0 * tilePx)).toInt() - 1
        val maxTx = floor(cxTile + w / (2.0 * tilePx)).toInt() + 1
        val minTy = max(0, floor(cyTile - h / (2.0 * tilePx)).toInt() - 1)
        val maxTy = min(maxT - 1, floor(cyTile + h / (2.0 * tilePx)).toInt() + 1)
        for (tx in minTx..maxTx) {
            val wx = ((tx % maxT) + maxT) % maxT
            for (ty in minTy..maxTy) {
                val key = "${basemap}_${zoom}_${wx}_$ty"
                val bmp = cache.get(key)
                val left = (w * 0.5 + (tx - cxTile) * tilePx).toFloat()
                val top = (h * 0.5 + (ty - cyTile) * tilePx).toFloat()
                if (bmp != null && !bmp.isRecycled) canvas.drawBitmap(bmp, null, RectF(left, top, left + tilePx, top + tilePx), tilePaint)
                else if (inflight.add(key)) {
                    scope.launch {
                        val loaded = tileStore.tile(basemap, zoom, wx, ty)
                        inflight.remove(key)
                        if (loaded != null) { cache.put(key, loaded); invalidate() }
                    }
                }
            }
        }
        if (routePts.size >= 2) {
            val path = Path()
            routePts.forEachIndexed { idx, pt ->
                val sx = (w * 0.5 + (GeoMath.lonToTileX(pt.lon, zoom) - cxTile) * tilePx).toFloat()
                val sy = (h * 0.5 + (GeoMath.latToTileY(pt.lat, zoom) - cyTile) * tilePx).toFloat()
                if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            }
            canvas.drawPath(path, routePaint)
        }
        val uLat = userLat
        val uLon = userLon
        if (uLat != null && uLon != null) {
            val ux = (w * 0.5 + (GeoMath.lonToTileX(uLon, zoom) - cxTile) * tilePx).toFloat()
            val uy = (h * 0.5 + (GeoMath.latToTileY(uLat, zoom) - cyTile) * tilePx).toFloat()
            canvas.save()
            canvas.translate(ux, uy)
            canvas.rotate(userBearing)
            val tri = Path().apply { moveTo(0f, -20f); lineTo(14f, 14f); lineTo(0f, 7f); lineTo(-14f, 14f); close() }
            canvas.drawPath(tri, puckFill)
            canvas.drawPath(tri, puckRing)
            canvas.restore()
        }
        val b = min(w, h).coerceIn(200, 800) * 0.085f
        val sz = b.coerceIn(44f, 64f)
        val pad = 16f
        val rx = w - pad - sz
        btnZoomIn.set(rx, pad, rx + sz, pad + sz)
        btnZoomOut.set(rx, pad + sz + 8f, rx + sz, pad + sz * 2f + 8f)
        btnCenter.set(rx, pad + (sz + 8f) * 2f, rx + sz, pad + sz * 3f + 16f)
        textPaint.textSize = sz * 0.50f
        listOf(btnZoomIn to "+", btnZoomOut to "-", btnCenter to "C").forEach { (r, lbl) ->
            canvas.drawRoundRect(r, 12f, 12f, badgePaint)
            canvas.drawText(lbl, r.centerX(), r.centerY() + textPaint.textSize * 0.35f, textPaint)
        }
        canvas.restore()
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!btnZoomIn.contains(event.x, event.y) && !btnZoomOut.contains(event.x, event.y) && !btnCenter.contains(event.x, event.y) && passThroughHit?.invoke(left + event.x, top + event.y) == true) return false
                lastX = event.x
                lastY = event.y
                dragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY
                if (dragging || hypot(dx.toDouble(), dy.toDouble()) > 10.0) {
                    dragging = true
                    followGps = false
                    val tx = GeoMath.lonToTileX(centerLon, zoom) - dx / 256.0
                    val ty = GeoMath.latToTileY(centerLat, zoom) - dy / 256.0
                    centerLon = GeoMath.tileXToLon(tx, zoom).coerceIn(-180.0, 180.0)
                    centerLat = GeoMath.tileYToLat(ty, zoom).coerceIn(-85.0, 85.0)
                    lastX = event.x
                    lastY = event.y
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging) {
                    when {
                        btnZoomIn.contains(event.x, event.y) -> { zoom = (zoom + 1).coerceAtMost(19); invalidate() }
                        btnZoomOut.contains(event.x, event.y) -> { zoom = (zoom - 1).coerceAtLeast(3); invalidate() }
                        btnCenter.contains(event.x, event.y) -> { followGps = true; userLat?.let { centerLat = it }; userLon?.let { centerLon = it }; invalidate() }
                    }
                }
                dragging = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> { dragging = false; return true }
        }
        return super.onTouchEvent(event)
    }
}
