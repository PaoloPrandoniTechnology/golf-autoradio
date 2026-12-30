package org.prandoni.autoradio.ui

import android.annotation.SuppressLint
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.key
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.prandoni.autoradio.BuildConfig
import java.io.File

/**
 * Percorso di un viaggio (lat, lon, km/h) su OpenStreetMap scurita, colorato per velocità come in Auto OBD: verde, ambra, rosso. Le soste in giallo.
 * La mappa è una sola e si ridisegna quando arrivano punti nuovi: nel viaggio in corso il percorso cresce.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun MappaPercorso(p: List<Triple<Double, Double, Double>>, soste: List<Pair<Double, Double>>, m: Modifier) {
    val ctx = LocalContext.current
    val c = C
    val mappa = remember(c.scuro) {
        Configuration.getInstance().apply {
            userAgentValue = "Golf/${BuildConfig.VERSION_NAME} (app privata)"     // richiesto dalle regole dei tile di OSM
            osmdroidBasePath = File(ctx.cacheDir, "osmdroid"); osmdroidTileCache = File(ctx.cacheDir, "osmdroid/tile")
        }
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK); setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            if (c.scuro) overlayManager.tilesOverlay.setColorFilter(android.graphics.ColorMatrixColorFilter(floatArrayOf(
                -0.22f, -0.44f, -0.09f, 0f, 200f, -0.22f, -0.44f, -0.09f, 0f, 208f, -0.22f, -0.44f, -0.09f, 0f, 225f, 0f, 0f, 0f, 1f, 0f)))
            overlayManager.tilesOverlay.loadingBackgroundColor = c.fondo.toArgb(); setBackgroundColor(c.fondo.toArgb())
        }
    }
    DisposableEffect(mappa) { mappa.onResume(); onDispose { mappa.onPause(); mappa.onDetach() } }
    // l'ultimo percorso disegnato, e quando la si è toccata: per un minuto non si ricentra, se no si perde lo spostamento fatto col dito
    val stato = remember(mappa) { arrayOf<Any?>(null, 0L) }
    // col tema cambia la mappa: la vista va rifatta, se no si disegna su quella vecchia già staccata e l'app si chiude (21/12/2026)
    key(mappa) { AndroidView({ mappa.apply { setOnTouchListener { _, _ -> stato[1] = org.prandoni.autoradio.adesso(); false } } }, m, update = {
        if (stato[0] != p to soste) { stato[0] = p to soste; disegna(it, p, soste, c, org.prandoni.autoradio.adesso() - stato[1] as Long > 60_000) }      // i dati dal vivo ridisegnano la pagina ogni secondo
    }) }
}

private fun disegna(v: MapView, p: List<Triple<Double, Double, Double>>, soste: List<Pair<Double, Double>>, c: Colori, centra: Boolean) = with(v) {
    overlays.clear()
    val geo = p.map { GeoPoint(it.first, it.second) }
    if (geo.isEmpty()) return@with invalidate()
    val d = resources.displayMetrics.density
    fun linea(l: List<GeoPoint>, colore: Int, larga: Float) = Polyline(this).apply {
        setPoints(l); outlinePaint.color = colore; outlinePaint.strokeWidth = larga; outlinePaint.strokeCap = Paint.Cap.ROUND; infoWindow = null }
    fun colore(x: Double) = (if (x < 50) c.verde else if (x < 90) c.ambra else c.rosso).toArgb()
    overlays += linea(geo, android.graphics.Color.argb(150, 0, 0, 0), 9 * d)
    var da = 0
    for (i in 1 until p.size) if (i == p.size - 1 || colore(p[i + 1].third) != colore(p[i].third)) { overlays += linea(geo.subList(da, i + 1), colore(p[i].third), 5 * d); da = i }
    fun punto(g: GeoPoint, col: Int, lato: Int) = Marker(this).apply {
        position = g; setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER); infoWindow = null; setOnMarkerClickListener { _, _ -> true }
        icon = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col); setStroke((2 * d).toInt(), android.graphics.Color.BLACK); setSize((lato * d).toInt(), (lato * d).toInt()) }
    }
    soste.forEach { overlays += punto(GeoPoint(it.first, it.second), 0xFFFFEB3B.toInt(), 12) }
    overlays += punto(geo.first(), c.testo.toArgb(), 14); overlays += punto(geo.last(), c.luce.toArgb(), 16)
    val riquadro = BoundingBox.fromGeoPointsSafe(geo).increaseByScale(1.25f)
    if (width == 0) addOnFirstLayoutListener { _, _, _, _, _ -> zoomToBoundingBox(riquadro, false) } else if (centra) zoomToBoundingBox(riquadro, false)
    invalidate()
}
