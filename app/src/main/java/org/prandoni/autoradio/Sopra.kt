package org.prandoni.autoradio

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Quello che sta sopra le altre app: il pulsante per tornare alla Home da Maps, con una barretta di comandi, e gli avvisi del telefono.
 * Viste semplici e non Compose: vivono nel servizio, senza una schermata. Solo sul thread principale.
 */
@SuppressLint("ClickableViewAccessibility", "SetTextI18n")
class Sopra(private val c: Context) {
    private val wm = c.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val h = Handler(Looper.getMainLooper())
    private val pref = Preferenze(c)
    private var pulsante: View? = null
    private var barra: View? = null
    private var avviso: View? = null
    private var homeDavanti = Stato.davanti      // la Golf aperta prima del servizio: il pulsante non va sopra la Golf stessa

    private val misure get() = c.resources.displayMetrics
    private fun d(v: Int) = (v * minOf(misure.widthPixels, misure.heightPixels) / 600f).toInt()      // stessa scala delle schermate: 600 unità sul lato corto
    private fun tondo(colore: Int, r: Int, bordo: Int) = GradientDrawable().apply { setColor(colore); cornerRadius = d(r).toFloat(); if (bordo != 0) setStroke(d(1).coerceAtLeast(1), bordo) }
    private fun tocco(colore: Int) = RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), tondo(colore, 12, 0), null)

    private fun param(l: Int, a: Int, dove: Int) = WindowManager.LayoutParams(l, a,
        @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply { gravity = dove }

    private fun metti(v: View, p: WindowManager.LayoutParams) = try { wm.addView(v, p); true } catch (_: Exception) { false }
    private fun via(v: View?) { v?.let { try { wm.removeView(it) } catch (_: Exception) {} } }

    private fun testo(t: String, dim: Int, colore: Int) = TextView(c).apply { text = t; setTextColor(colore); setTextSize(TypedValue.COMPLEX_UNIT_PX, d(dim).toFloat()) }
    private fun tasto(dove: LinearLayout, t: String, colore: Int, f: (TextView) -> Unit) {
        val v = testo(t, 20, Color.WHITE).apply { gravity = Gravity.CENTER; background = tocco(colore); setPadding(d(20), 0, d(20), 0); minWidth = d(76) }
        v.setOnClickListener { f(v) }
        dove.addView(v, LinearLayout.LayoutParams(-2, d(76)).apply { marginStart = d(8) })
    }

    fun home(davanti: Boolean) { homeDavanti = davanti; aggiorna() }

    fun aggiorna() {
        val serve = !homeDavanti && pref.pulsante && pref.pronta && puoStareSopra(c)
        if (!serve) { via(pulsante); pulsante = null; chiudiBarra() } else if (pulsante == null) mostraPulsante()
    }

    private fun mostraPulsante() {
        val v = ImageView(c).apply { setImageResource(R.drawable.icona); alpha = 0.9f; contentDescription = "Torna alla Home" }
        val p = param(d(76), d(76), Gravity.START or Gravity.TOP)
        p.x = d(6); p.y = (misure.heightPixels * pref.pulsanteY).toInt()
        var y0 = 0f; var base = 0; var mosso = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { y0 = e.rawY; base = p.y; mosso = false }
                MotionEvent.ACTION_MOVE -> if (mosso || abs(e.rawY - y0) > d(12)) {
                    mosso = true; p.y = (base + e.rawY - y0).toInt().coerceIn(0, misure.heightPixels - d(80))
                    try { wm.updateViewLayout(v, p) } catch (_: Exception) {}
                }
                MotionEvent.ACTION_UP -> if (mosso) pref.pulsanteY = p.y.toFloat() / misure.heightPixels else if (barra == null) mostraBarra(p.y) else chiudiBarra()
            }
            true
        }
        if (metti(v, p)) pulsante = v
    }

    private val chiudiDopo = Runnable { chiudiBarra() }
    private fun chiudiBarra() { h.removeCallbacks(chiudiDopo); via(barra); barra = null }

    private fun mostraBarra(y: Int) {
        val r = LinearLayout(c).apply { background = tondo(FONDO, 18, 0x33FFFFFF); setPadding(0, d(8), d(8), d(8)) }
        tasto(r, "Home", BLU) { chiudiBarra(); Apri.home(c, "home") }
        if (Stato.legame.value == Legame.COLLEGATO) {
            val suona = Stato.brano.value.suona
            tasto(r, if (suona) "Pausa" else "Play", GRIGIO) { Servizio.musica(if (suona) "pausa" else "play"); chiudiBarra() }
            if (Stato.brano.value.avanti) tasto(r, "Avanti", GRIGIO) { Servizio.musica("avanti") }
            var armato = false                              // due tocchi: uno per sbaglio non apre il cancello
            tasto(r, "Cancello", GRIGIO) { v -> if (armato) { Servizio.casa("cancello"); chiudiBarra() } else { armato = true; v.text = "Conferma apertura"; v.background = tocco(AMBRA) } }
        }
        tasto(r, "Chiudi", GRIGIO) { chiudiBarra() }
        val p = param(-2, -2, Gravity.START or Gravity.TOP).apply { x = d(90); this.y = (y - d(8)).coerceIn(0, misure.heightPixels - d(92)) }
        if (metti(r, p)) { barra = r; h.postDelayed(chiudiDopo, 8000) }
    }

    private val toglie = Runnable { via(avviso); avviso = null }

    /** Striscia in basso per 12 secondi, sopra qualunque app: in alto coprirebbe la prossima svolta di Maps. */
    fun avviso(a: Avviso) {
        if (!puoStareSopra(c)) return
        h.removeCallbacks(toglie); toglie.run()
        val r = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; background = tondo(FONDO, 18, 0x6600B0F0); setPadding(d(20), d(12), d(12), d(12)) }
        val testi = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        fun riga(t: String, dim: Int, colore: Int, righe: Int, forte: Boolean = false) = testi.addView(testo(t, dim, colore).apply {
            maxLines = righe; ellipsize = TextUtils.TruncateAt.END; if (forte) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
        riga(a.app, 20, 0xFF7FB8E8.toInt(), 1)
        if (a.da.isNotBlank()) riga(a.da, 22, Color.WHITE, 1, true)
        if (a.testo.isNotBlank()) riga(a.testo, 20, 0xFFC6D2E2.toInt(), 2)
        r.addView(testi, LinearLayout.LayoutParams(0, -2, 1f))
        fun chiude(f: () -> Unit = {}): (TextView) -> Unit = { f(); h.removeCallbacks(toglie); toglie.run() }
        tasto(r, "Leggi", BLU, chiude { Servizio.leggi(a) })
        tasto(r, "Chiudi", GRIGIO, chiude())
        if (metti(r, param(minOf(d(780), misure.widthPixels - d(40)), -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { y = d(14) })) { avviso = r; h.postDelayed(toglie, 12_000) }
    }

    fun chiudi() { h.removeCallbacksAndMessages(null); via(pulsante); via(barra); via(avviso); pulsante = null; barra = null; avviso = null }

    private companion object {
        const val FONDO = 0xF50A1424.toInt(); const val BLU = 0xFF0A4FA3.toInt(); const val GRIGIO = 0xFF16243A.toInt(); const val AMBRA = 0xFFA85F00.toInt()
    }
}
