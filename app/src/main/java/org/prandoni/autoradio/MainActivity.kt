package org.prandoni.autoradio

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.prandoni.autoradio.ui.Schermo

/** L'unica schermata: le pagine sono in ui/. Le viste web restano qui, così passando da una pagina all'altra non si ricaricano. */
class MainActivity : ComponentActivity() {
    val pref by lazy { Preferenze(this) }
    private val web = HashMap<String, Web>()

    /** La vista web con questo nome, creata la prima volta. */
    fun web(nome: String) = web.getOrPut(nome) { Web(this).apply { senzaGpu = nome == "casa" } }
    /** I timer delle viste web sono di tutta l'app: si fermano solo se non se ne vede un'altra. */
    fun nessunAltraDavanti(w: Web) = web.values.none { it !== w && it.isAttachedToWindow }
    fun dimentica(w: Web) { val davanti = w.isAttachedToWindow; w.esciPieno(); web.entries.removeAll { it.value === w }; (w.parent as? android.view.ViewGroup)?.removeView(w); w.destroy(); if (davanti) Stato.pagina.value = "home" }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Stato.aperta = true
        if (b == null) Servizio.diario("Golf aperta " + when { intent.hasCategory(Intent.CATEGORY_HOME) -> "come schermata iniziale"; intent.hasCategory(Intent.CATEGORY_LAUNCHER) -> "dall'icona"; else -> "da sola" })
        Servizio.avvia(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (android.os.Build.VERSION.SDK_INT >= 24) window.addOnFrameMetricsAvailableListener({ _, m, _ -> Registro.fotogramma(m.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1e6) }, android.os.Handler(mainLooper))
        setContent { Schermo(this) }
        // Home Assistant sul browser della radio impiega 15 s e più ad aprirsi: si prepara in sottofondo, così la pagina Casa è subito pronta.
        // Un minuto dopo l'avvio, quando Maps e l'audio sono già partiti; poi, se non la si guarda, si ferma
        window.decorView.postDelayed({ if (!isDestroyed && pref.casa.isNotEmpty()) web("casa").vai(pref.casa + org.prandoni.autoradio.ui.PLANCIA) }, 60_000)
        window.decorView.postDelayed({ if (!isDestroyed) web["casa"]?.takeIf { !it.isAttachedToWindow }?.ferma() }, 100_000)
    }

    fun pieno() = WindowInsetsControllerCompat(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (pref.pieno) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(su: Boolean) { super.onWindowFocusChanged(su); if (su) pieno() }
    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if (i.hasCategory(Intent.CATEGORY_HOME)) Stato.pagina.value = "home"       // tasto Home della radio
    }
    override fun onStart() { super.onStart(); Stato.davanti = true; Servizio.davanti(true); web.values.forEach { if (it.isAttachedToWindow) it.torna() } }
    override fun onStop() { Stato.davanti = false; Servizio.davanti(false); web.values.forEach { it.onPause() }; super.onStop() }
    override fun onDestroy() { Stato.aperta = false; web.values.forEach { it.destroy() }; web.clear(); super.onDestroy() }
}
