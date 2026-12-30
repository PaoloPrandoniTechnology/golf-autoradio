package org.prandoni.autoradio

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaFormat
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import android.os.Handler
import android.os.Looper
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue

/** Lo schermo del telefono dedicato alla radio: il video arriva dal canale, i tocchi tornano indietro. L'app gira sul telefono, qui si vede soltanto. */
object Proiezione {
    /** App che si sta mostrando. */
    val app = MutableStateFlow("")
    /** Perché non si vede; "" se va. */
    val guaio = MutableStateFlow("")
    /** È arrivato il primo fotogramma dell'ultima richiesta. */
    val accesa = MutableStateFlow(false)

    @Volatile private var superficie: Surface? = null
    /** La radio sta mostrando il telefono, in una pagina o nella Home. */
    val davanti get() = superficie != null
    private var codec: MediaCodec? = null
    private var misura = 0 to 0
    /** L'ultimo formato del telefono (dimensioni e parametri): serve a rifare il decodificatore se si pianta. */
    private var formato: ByteArray? = null
    /** Dopo un guaio si buttano i fotogrammi finché non ne arriva uno completo; da quando. */
    @Volatile private var aspettaDa = 0L
    @Volatile private var chiesta = 0L
    private val h = Handler(Looper.getMainLooper())
    /** Il video arriva dal filo del canale e si decodifica qui, in disparte: un decodificatore lento non deve far aspettare tocchi e comandi. */
    private val fila = LinkedBlockingQueue<ByteArray>(90)
    init { Thread({ while (true) try { metti(fila.take()) } catch (_: InterruptedException) {} }, "video-fila").start() }

    /** Dice al telefono cosa mostrare e quanto è grande il riquadro; da ripetere a ogni collegamento. */
    fun chiedi() {
        val (l, a) = misura
        accesa.value = false; guaio.value = ""
        if (superficie != null && l > 0) Servizio.manda(JSONObject().put("t", "schermo").put("l", l).put("a", a).put("p", app.value))
    }

    /** Chiudendo quella davanti se ne scopre un'altra: i pulsanti devono dire quella giusta. */
    fun davanti(p: String?) { if (p != null && superficie != null) app.value = p }

    /** Solo un'altra app, sullo stesso schermo. */
    fun apri(p: String) {
        if (app.value == p && superficie == null) return
        app.value = p
        if (superficie != null) Servizio.manda(JSONObject().put("t", "apri").put("p", p))
    }

    /** "Schermo via" parte solo se dopo un attimo non ne è arrivato un altro: cambiando vista (Home, Intero) il telefono non deve smontarlo e rifarlo. */
    private val via = Runnable { if (superficie == null) Servizio.manda(JSONObject().put("t", "schermo").put("l", 0)) }
    @Synchronized private fun su(s: Surface, l: Int, a: Int) { h.removeCallbacks(via); basta(); fila.clear(); superficie = s; misura = l to a }
    /** Solo se è ancora quella mostrata: cambiando pagina la nuova può arrivare prima che sparisca la vecchia. */
    @Synchronized private fun giu(s: Surface?) { if (s !== superficie) return; basta(); fila.clear(); superficie = null; h.removeCallbacks(via); h.postDelayed(via, 1500) }
    @Synchronized private fun basta() { codec?.let { try { it.stop() } catch (_: Exception) {}; it.release() }; codec = null }

    /** Un blocco video del canale: il primo di ogni schermo dice il formato. Se la fila è piena il decodificatore non sta dietro: si riparte dal prossimo fotogramma completo. */
    fun video(b: ByteArray) { if (!fila.offer(b)) { fila.clear(); perso("fila del video piena") } }

    /** Si buttano i fotogrammi fino al prossimo completo, chiesto subito al telefono; se non arriva in 8 s si richiede lo schermo intero. */
    private fun perso(perche: String) {
        val ora = adesso()
        if (aspettaDa == 0L) { aspettaDa = ora; Servizio.diario("video: $perche, aspetto un fotogramma completo") }
        if (ora - chiesta > 2000) { chiesta = ora; Servizio.manda(JSONObject().put("t", "chiave")) }
    }

    private fun nuovo(s: Surface, f: ByteArray) {
        basta()
        val x = ByteBuffer.wrap(f, 2, f.size - 2); val l = x.short.toInt(); val a = x.short.toInt()
        // copia apposta: su Android 9 setByteBuffer ignora lo scostamento di un buffer affettato
        val c = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec = c
        c.configure(MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, l, a).apply { setByteBuffer("csd-0", ByteBuffer.wrap(f.copyOfRange(6, f.size))); setInteger(MediaFormat.KEY_PRIORITY, 0); setInteger("vdec-lowlatency", 1); setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, l * a) }, s, null, 0)
        c.start(); Thread({ mostra(c) }, "video").start()
    }

    @Synchronized private fun metti(b: ByteArray) {
        val s = superficie ?: return
        try {
            if (b[1] == 1.toByte()) { formato = b; aspettaDa = 0; nuovo(s, b); return }
            if (aspettaDa != 0L) {
                if (!chiave(b)) { if (adesso() - aspettaDa > 8000) { aspettaDa = 0; h.post { chiedi() } }; return }
                aspettaDa = 0; Servizio.diario("video ripartito")
                if (codec == null) formato?.let { nuovo(s, it) }
            }
            val c = codec ?: return
            var n = -1; var giri = 0
            while (n < 0 && giri++ < 50) n = c.dequeueInputBuffer(20_000)      // ogni fotogramma dipende dal precedente: non se ne può saltare uno
            if (n < 0) throw IllegalStateException("decodificatore fermo")
            val buf = c.getInputBuffer(n)!!
            if (b.size - 2 > buf.capacity()) { c.queueInputBuffer(n, 0, 0, 0, 0); return perso("fotogramma più grande del posto (${b.size} byte)") }
            buf.put(b, 2, b.size - 2); c.queueInputBuffer(n, 0, b.size - 2, System.nanoTime() / 1000, 0)
        } catch (e: Exception) { basta(); perso("$e") }       // si rifà il decodificatore al prossimo fotogramma completo
    }

    private fun mostra(c: MediaCodec) {
        val i = MediaCodec.BufferInfo()
        try { while (codec === c) { val n = c.dequeueOutputBuffer(i, 100_000); if (n >= 0) { c.releaseOutputBuffer(n, true); Registro.conta("video"); accesa.value = true; guaio.value = "" } } } catch (_: Exception) {}       // fermato mentre aspettava
    }

    fun tasto(k: Int) = Servizio.manda(JSONObject().put("t", "tasto").put("k", k))

    // TextureView e non SurfaceView: dentro Compose quella cancella anche ciò che ha intorno
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    class Vista(c: Context) : TextureView(c), TextureView.SurfaceTextureListener {
        private var mia: Surface? = null
        init { surfaceTextureListener = this }
        override fun onSurfaceTextureAvailable(t: SurfaceTexture, l: Int, a: Int) { val s = Surface(t); mia = s; su(s, l and -8, a and -8); chiedi() }
        override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, l: Int, a: Int) = onSurfaceTextureAvailable(t, l, a)
        override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { giu(mia); return true }
        override fun onSurfaceTextureUpdated(t: SurfaceTexture) {}

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val p = JSONArray()
            for (i in 0 until e.pointerCount) p.put(e.getPointerId(i)).put((e.getX(i) / width * 10_000).toInt().coerceIn(0, 9999)).put((e.getY(i) / height * 10_000).toInt().coerceIn(0, 9999))
            Servizio.manda(JSONObject().put("t", "tocco").put("a", e.action).put("p", p))
            return true
        }
    }
}

/** Il fotogramma H.264 è completo (IDR, o comincia coi parametri SPS): un decodificatore nuovo può ripartire da qui. Si guarda dal byte [da]. */
fun chiave(b: ByteArray, da: Int = 2): Boolean {
    var i = da
    while (i + 3 < b.size) {
        if (b[i] == 0.toByte() && b[i + 1] == 0.toByte() && b[i + 2] == 1.toByte()) {
            when (b[i + 3].toInt() and 0x1F) { 5, 7 -> return true; 1 -> return false }      // 1 = fotogramma che dipende dal precedente: inutile cercare oltre
            i += 3
        } else i++
    }
    return false
}
