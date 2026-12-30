package org.prandoni.autoradio

import android.app.ActivityManager
import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Com'è andata in auto, per capirlo a casa: una volta al minuto i numeri vanno al telefono, che li manda al database con il suo diario.
 * Quello che succede a telefono scollegato si tiene qui e parte al collegamento dopo.
 */
object Registro {
    private var f: File? = null
    private val ora = SimpleDateFormat("dd/MM HH:mm:ss", Locale.ITALY)
    private val v = HashMap<String, Double>()
    private var da = 0L; private var cpu = 0L

    fun apri(c: Context) {
        f = File(c.filesDir, "registro.txt")
        val prima = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> try { tieni("APP CADUTA (${t.name}): ${e.stackTraceToString().take(420)}") } catch (_: Throwable) {}; prima?.uncaughtException(t, e) }
    }

    @Synchronized fun tieni(m: String) { val f = f ?: return; f.writeText(((if (f.exists()) f.readLines().takeLast(59) else emptyList()) + "${ora.format(Date())} ${m.replace('\n', ' ')}").joinToString("\n")) }
    /** Le righe tenute da parte, una volta sola. */
    @Synchronized fun tenute(): List<String> = f?.takeIf { it.exists() }?.let { x -> x.readLines().also { x.delete() } } ?: emptyList()

    @Synchronized fun conta(k: String, n: Double = 1.0) { v[k] = (v[k] ?: 0.0) + n }
    @Synchronized fun massimo(k: String, n: Double) { v[k] = maxOf(v[k] ?: n, n) }
    @Synchronized fun metti(k: String, n: Double) { v[k] = n }

    /** Andata e ritorno di un messaggio col telefono. */
    fun eco(ms: Double) { conta("eco_n"); conta("eco_somma", ms); massimo("eco_max", ms) }
    /** Un fotogramma dell'interfaccia. */
    fun fotogramma(ms: Double) { conta("ui_n"); if (ms > 50) conta("ui_lenti"); massimo("ui_max", ms) }

    /** I numeri dall'ultima volta, e si riparte da zero. */
    @Synchronized fun minuto(c: Context): JSONObject {
        val o = JSONObject(); v.forEach { (k, n) -> o.put(k, Math.round(n * 10) / 10.0) }; v.clear()
        val t = adesso(); val cp = android.os.Process.getElapsedCpuTime()
        if (da > 0) { o.put("secondi", (t - da) / 1000.0); o.put("cpu", Math.round(100.0 * (cp - cpu) / (t - da))) }       // 100 = un processore intero
        da = t; cpu = cp
        val m = ActivityManager.MemoryInfo(); c.getSystemService(ActivityManager::class.java).getMemoryInfo(m); o.put("memoria_mb", m.availMem shr 20)
        try { File("/sys/class/thermal/thermal_zone0/temp").readText().trim().toDouble().let { o.put("gradi", if (it > 1000) it / 1000 else it) } } catch (_: Exception) {}     // molte radio non la fanno leggere
        return o
    }
}
