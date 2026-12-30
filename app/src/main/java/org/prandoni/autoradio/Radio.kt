package org.prandoni.autoradio

import android.content.IntentFilter
import android.content.BroadcastReceiver
import android.os.UserManager
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.prandoni.comune.Canale
import java.util.concurrent.TimeUnit
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** L'app Golf per l'autoradio: una Home con navigazione, musica, dati dell'auto, casa e video. I dati arrivano dal telefono (Auto OBD). */
class Radio : Application() {
    override fun onCreate() {
        super.onCreate()
        // partita col primo segnale dell'avvio, prima dello sblocco: file e preferenze non si leggono ancora, si parte appena si può
        if (getSystemService(UserManager::class.java)?.isUserUnlocked == false) registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { unregisterReceiver(this); parti() }
        }, IntentFilter(Intent.ACTION_USER_UNLOCKED)) else parti()
    }
    private var partita = false
    @Synchronized fun parti() { if (partita) return; partita = true; Registro.apri(this); Servizio.avvia(this); Thread(::compila).start() }

    /**
     * Android 9 non compila le app installate da chiavetta: le interpreta, e su una radio si vede. Glielo si chiede una volta per versione, subito,
     * e l'app riparte da sola una volta per usare quella compilata. Se non riesce o ci mette troppo si va avanti così.
     */
    private fun compila() {
        val p = Preferenze(this); if (p.compilata == BuildConfig.VERSION_CODE) return
        Stato.prepara.value = true
        p.compila(BuildConfig.VERSION_CODE, "non finita")       // scritto prima: qualunque cosa succeda, non ci riprova a ogni avvio
        val esito = try {
            val c = ProcessBuilder("cmd", "package", "compile", "-m", "speed", "-f", packageName).redirectErrorStream(true).start()
            if (c.waitFor(90, TimeUnit.SECONDS)) c.inputStream.bufferedReader().readText().trim().take(200) else "troppo lenta"
        } catch (e: Exception) { "$e" }
        p.compila(BuildConfig.VERSION_CODE, esito); android.util.Log.i("Golf", "compilazione: $esito"); Registro.tieni("compilazione: $esito")
        if (esito != "Success") { Stato.prepara.value = false; return }
        while (Stato.aperta && !Stato.davanti) Thread.sleep(300)        // sta dando un permesso nelle impostazioni: si aspetta che torni
        if (Stato.aperta) getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, System.currentTimeMillis() + 300,
            PendingIntent.getActivity(this, 9, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK), PendingIntent.FLAG_IMMUTABLE))
        android.os.Process.killProcess(android.os.Process.myPid())        // il servizio lo riavvia Android
    }
}

/** Scelte dell'app, salvate sulla radio. */
class Preferenze(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("radio", Context.MODE_PRIVATE)
    private fun metti(f: SharedPreferences.Editor.() -> Unit) = p.edit().apply(f).apply()
    var chiave: ByteArray? get() = p.getString("chiave", null)?.let(Canale::bytes); set(v) = metti { putString("chiave", v?.let(Canale::hex)) }
    /** Cosa si apre quando si accende l'auto: pacchetto di un'app del telefono, o una pagina. */
    var avvio get() = p.getString("avvio", MAPS)!!.let { if (it == "vista") "home" else it }; set(v) = metti { putString("avvio", v) }
    var tema get() = p.getInt("tema", 0); set(v) = metti { putInt("tema", v) }                    // 0 automatico, 1 scuro, 2 chiaro
    /** Al centro della Home: il navigatore del telefono o i dati del viaggio. */
    var mappaInHome get() = p.getBoolean("mappa_home", true); set(v) = metti { putBoolean("mappa_home", v) }
    var pulsante get() = p.getBoolean("pulsante", true); set(v) = metti { putBoolean("pulsante", v) }
    var pulsanteY get() = p.getFloat("pulsante_y", 0.5f); set(v) = metti { putFloat("pulsante_y", v) }
    var avvisi get() = p.getBoolean("avvisi", true); set(v) = metti { putBoolean("avvisi", v) }
    var leggiDaSola get() = p.getBoolean("leggi", false); set(v) = metti { putBoolean("leggi", v) }
    var navigatore get() = p.getString("navigatore", MAPS)!!; set(v) = metti { putString("navigatore", v) }        // l'ultimo usato tra Maps e Waze
    var paginaPlancia get() = p.getInt("pagina_plancia", 0); set(v) = metti { putInt("pagina_plancia", v) }
    var pieno get() = p.getBoolean("pieno", true); set(v) = metti { putBoolean("pieno", v) }
    var indirizzo get() = p.getString("indirizzo", "")!!; set(v) = metti { putString("indirizzo", v) }   // "" = il telefono che dà internet
    var casa get() = p.getString("casa", BuildConfig.CASA)!!; set(v) = metti { putString("casa", v) }
    var pronta get() = p.getBoolean("pronta4", false); set(v) = metti { putBoolean("pronta4", v) }        // preparazione finita; il numero cambia se c'è un permesso nuovo da dare
    var traffico get() = p.getLong("traffico", 0L); set(v) = metti { putLong("traffico", v) }
    val compilata get() = p.getInt("compilata", 0)
    val esitoCompila get() = p.getString("esito_compila", "")!!
    /** Scritto subito su disco: un attimo dopo l'app si chiude. */
    @SuppressLint("ApplySharedPref") fun compila(versione: Int, esito: String) { p.edit().putInt("compilata", versione).putString("esito_compila", esito).commit() }
    /** Versione che ha già raccontato al diario cosa c'è sulla radio che chiude le app ([Soste]). */
    var soste get() = p.getInt("soste", 0); set(v) = metti { putInt("soste", v) }
    var mese get() = p.getInt("mese", -1); set(v) = metti { putInt("mese", v) }

    companion object { const val MAPS = "com.google.android.apps.maps"; const val WAZE = "com.waze" }
}

data class Svolta(val dir: String, val metri: Int?)
data class Vivo(val viaggio: Boolean = false, val v: Map<String, Double> = emptyMap(), val allarmi: List<String> = emptyList(), val limite: Int? = null,
                val batteria: Int? = null, val svolta: Svolta? = null, val carica: Boolean? = null, val segnale: Int? = null,
                /** I sensori in allarme, per colorare di rosso i loro strumenti nella plancia. */
                val allarmiId: Set<String> = emptySet())
data class Brano(val pkg: String = "", val app: String = "", val titolo: String = "", val artista: String = "", val suona: Boolean = false, val durata: Long = 0,
                 val pos: Long = 0, val avanti: Boolean = false, val indietro: Boolean = false, val cerca: Boolean = false, val vol: Int = 0, val volMax: Int = 15,
                 val da: Long = 0) {
    fun posizione(ora: Long) = (pos + if (suona) ora - da else 0).let { if (durata > 0) it.coerceIn(0, durata) else it.coerceAtLeast(0) }
}
data class Avviso(val app: String, val da: String, val testo: String, val messaggio: Boolean)
data class AppTelefono(val pkg: String, val nome: String, val icona: Bitmap? = null)
/** Un'app aperta sullo schermo della radio; [id] serve a chiuderla. */
data class Aperta(val id: Int, val pkg: String, val nome: String)
data class Voce(val id: String, val titolo: String, val sotto: String, val suona: Boolean, val apre: Boolean)
/** [voci] null = l'app non apre i suoi elenchi. */
data class Elenco(val pkg: String, val id: String, val voci: List<Voce>?)
data class Guasto(val dove: String, val codice: String, val testo: String, val presente: Boolean, val effetto: String = "", val cosa: String = "")
data class Viaggio(val inizio: Long, val fine: Long, val km: Double, val kmL: Double?)
/** Una scadenza dell'auto: [data] AAAA-MM-GG e [giorni] che mancano (negativi se passata), oppure [km] che mancano (tagliando). */
data class Scadenza(val nome: String, val data: String, val giorni: Int?, val km: Double?)
data class Spesa(val km: Double, val litri: Double, val euro: Double)
/** [letti]: ora dell'ultima lettura dei guasti, 0 se non si sa. Scadenze e riepiloghi arrivano col messaggio "dati" (Auto OBD 2.52 e dopo). */
data class Info(val app: String = "", val apk: Int = 0, val scadenza: String = "", val km: Double? = null, val guasti: List<Guasto> = emptyList(), val viaggi: List<Viaggio> = emptyList(),
                val letti: Long = 0, val scadenze: List<Scadenza> = emptyList(), val settimana: Spesa? = null, val mese: Spesa? = null)
/** Un rifornimento del telefono; la foto del display si chiede a parte. */
data class Pieno(val quando: Long, val litri: Double?, val euro: Double?, val prezzo: Double?, val km: Double?, val pieno: Boolean, val distributore: String, val foto: Boolean)

enum class Legame { SENZA_RETE, CERCO, DA_ABBINARE, COLLEGATO }

/** I messaggi del telefono diventano questi dati. Un campo che manca prende il valore di riserva: niente eccezioni. Senza Android, provato da MessaggiTest. */
object Messaggi {
    private fun JSONObject.num(k: String) = if (!has(k) || isNull(k)) null else optDouble(k).takeIf { it.isFinite() }
    private fun <T> JSONObject.lista(k: String, f: (JSONObject) -> T?) = optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(f) } }.orEmpty()
    private fun JSONObject.testi(k: String) = optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).ifEmpty { null } } }.orEmpty()

    fun vivo(m: JSONObject): Vivo {
        val o = m.optJSONObject("v") ?: JSONObject()
        return Vivo(m.optBoolean("viaggio"), o.keys().asSequence().mapNotNull { k -> o.num(k)?.let { k to it } }.toMap(),
            m.testi("allarmi"), m.num("lim")?.toInt(), m.num("batt")?.toInt()?.takeIf { it in 0..100 },
            m.optJSONObject("svolta")?.let { Svolta(it.optString("dir"), it.num("metri")?.toInt()) },
            if (m.has("carica")) m.optBoolean("carica") else null, m.num("segnale")?.toInt()?.takeIf { it in -1..4 }, m.testi("allarmiId").toSet())
    }
    fun brano(m: JSONObject, ora: Long) = Brano(m.optString("pkg"), m.optString("app"), m.optString("titolo"), m.optString("artista"), m.optBoolean("suona"), m.optLong("durata"),
        m.optLong("pos"), m.optBoolean("avanti"), m.optBoolean("indietro"), m.optBoolean("cerca"), m.optInt("vol"), m.optInt("volMax", 15).coerceAtLeast(1), ora)
    fun app(m: JSONObject, icona: (String) -> Bitmap? = { null }) = m.lista("l") { x -> x.optString("p").ifEmpty { null }?.let { AppTelefono(it, x.optString("n", it), icona(x.optString("i"))) } }
    fun aperte(m: JSONObject) = m.lista("l") { x -> x.optString("p").ifEmpty { null }?.let { Aperta(x.optInt("id"), it, x.optString("n", it)) } }
    fun elenco(m: JSONObject) = Elenco(m.optString("p"), m.optString("id"), if (!m.optBoolean("ok")) null else m.lista("l") {
        Voce(it.optString("id"), it.optString("titolo"), it.optString("sotto"), it.optBoolean("suona"), it.optBoolean("apre")) })
    private fun guasti(m: JSONObject) = m.lista("guasti") { Guasto(it.optString("dove"), it.optString("codice"), it.optString("testo"), it.optBoolean("presente"), it.optString("effetto"), it.optString("cosa")) }
    private fun viaggi(m: JSONObject) = m.lista("viaggi") { x -> if (!x.has("inizio")) null else Viaggio(x.optLong("inizio"), x.optLong("fine"), x.num("km") ?: 0.0, x.num("kml")) }
    /** Il saluto del telefono. Tiene quello che sa solo il messaggio "dati", e la spiegazione dei guasti che c'erano già. */
    fun info(m: JSONObject, prima: Info = Info()): Info {
        val spiegati = prima.guasti.associateBy { it.dove to it.codice }
        return prima.copy(app = m.optString("app"), apk = m.optInt("apk"), scadenza = m.optString("scadenza"), km = m.num("km"), viaggi = viaggi(m),
            guasti = guasti(m).map { g -> spiegati[g.dove to g.codice]?.let { g.copy(effetto = g.effetto.ifEmpty { it.effetto }, cosa = g.cosa.ifEmpty { it.cosa }) } ?: g })
    }
    /** Guasti spiegati, scadenze e riepiloghi, mandati di nuovo dal telefono quando cambiano. */
    fun dati(m: JSONObject, prima: Info = Info()): Info {
        fun spesa(o: JSONObject?) = o?.let { Spesa(it.num("km") ?: 0.0, it.num("litri") ?: 0.0, it.num("euro") ?: 0.0) }
        val r = m.optJSONObject("riepilogo")
        return prima.copy(km = if (m.has("km")) m.num("km") else prima.km, letti = m.optLong("letti", prima.letti), guasti = if (m.has("guasti")) guasti(m) else prima.guasti,
            scadenze = if (m.has("scadenze")) m.lista("scadenze") { x -> x.optString("nome").ifEmpty { null }?.let { Scadenza(it, x.optString("data"), x.num("giorni")?.toInt(), x.num("km")) } } else prima.scadenze,
            settimana = spesa(r?.optJSONObject("settimana")) ?: prima.settimana, mese = spesa(r?.optJSONObject("mese")) ?: prima.mese,
            viaggi = if (m.has("viaggi")) viaggi(m) else prima.viaggi)
    }
    /** Il percorso: terne lat, lon, km/h. */
    fun punti(m: JSONObject): List<Triple<Double, Double, Double>> {
        val p = m.optJSONArray("p") ?: return emptyList()
        return (0 until p.length() / 3).mapNotNull { i -> Triple(p.optDouble(i * 3), p.optDouble(i * 3 + 1), p.optDouble(i * 3 + 2)).takeIf { it.first.isFinite() && it.second.isFinite() } }
            .map { if (it.third.isFinite()) it else it.copy(third = 0.0) }
    }
    fun rifornimenti(m: JSONObject) = m.lista("l") { x -> if (!x.has("quando")) null else Pieno(x.optLong("quando"), x.num("litri"), x.num("euro"), x.num("prezzo"), x.num("km"),
        x.optBoolean("pieno"), x.optString("distributore"), x.optBoolean("foto")) }
}

/** Stato dell'app, riempito dal [Servizio] e letto dalle schermate. */
object Stato {
    /** Android sta compilando l'app appena installata: poi riparte da sola. */
    val prepara = MutableStateFlow(false)
    /** La schermata esiste, ed è davanti. */
    @Volatile var aperta = false
    @Volatile var davanti = false
    /** Il telefono è in chiamata. */
    @Volatile var chiamata = false
    val legame = MutableStateFlow(Legame.CERCO)
    val vivo = MutableStateFlow(Vivo())
    val brano = MutableStateFlow(Brano())
    val copertina = MutableStateFlow<Bitmap?>(null)
    val app = MutableStateFlow(emptyList<AppTelefono>())
    /** Le app del telefono che si possono mostrare qui, scelte in Auto OBD. */
    val telefono = MutableStateFlow(emptyList<AppTelefono>())
    /** Le app aperte sullo schermo della radio, quella davanti per prima; null finché il telefono non risponde. */
    val aperte = MutableStateFlow<List<Aperta>?>(null)
    val elenco = MutableStateFlow<Elenco?>(null)
    /** Il viaggio aperto nella pagina Auto, come lo manda il telefono. */
    val viaggio = MutableStateFlow<JSONObject?>(null)
    /** Il percorso del viaggio in corso (lat, lon, km/h), per la mappa che cresce nella Home. */
    val percorsoOra = MutableStateFlow<List<Triple<Double, Double, Double>>>(emptyList())
    val info = MutableStateFlow(Info())
    /** I rifornimenti chiesti al telefono; null finché non risponde. */
    val rifornimenti = MutableStateFlow<List<Pieno>?>(null)
    /** La foto del display del distributore: il rifornimento a cui è legata, e la foto (null se non c'è). */
    val foto = MutableStateFlow<Pair<Long, Bitmap?>?>(null)
    /** Il pannello delle app aperte sulla radio è aperto. */
    val pannelloAperte = MutableStateFlow(false)
    /** Un viaggio da aprire nella pagina Auto, chiesto toccando quello della Home. */
    val apriViaggio = MutableStateFlow<Long?>(null)
    /** Risposta breve a un comando, mostrata per qualche secondo. */
    val esito = MutableStateFlow<Pair<String, Boolean>?>(null)
    /** Numero da confrontare durante l'abbinamento. */
    val numero = MutableStateFlow<String?>(null)
    val problema = MutableStateFlow("")
    /** Aggiornamento in arrivo: 0..1, null se fermo. */
    val scarico = MutableStateFlow<Float?>(null)
    val giorno = MutableStateFlow(true)
    val pagina = MutableStateFlow("home")
    @Volatile var posizione: Pair<Double, Double>? = null

    fun scollegato() { vivo.value = Vivo(); brano.value = Brano(); copertina.value = null; elenco.value = null; pannelloAperte.value = false }
    /** Un'immagine del telefono, rimpicciolita se serve a [lato] pixel: una copertina enorme non deve far chiudere l'app per mancanza di memoria. */
    fun immagine(b64: String, lato: Int = 512): Bitmap? = if (b64.isEmpty()) null else try {
        val b = Base64.decode(b64, Base64.DEFAULT)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o)
        var k = 1; while (maxOf(o.outWidth, o.outHeight) / k > lato) k *= 2
        BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = k })
    } catch (_: Throwable) { null }
}

/** Altezza del sole in gradi: di giorno il tema chiaro, col buio quello scuro. Precisione di circa mezzo grado. */
object Sole {
    fun altezza(ms: Long, lat: Double, lon: Double): Double {
        val g = ms / 86_400_000.0 - 10957.5                                        // giorni dal 1/1/2000 a mezzogiorno
        val l = Math.toRadians(280.46 + 0.9856474 * g); val a = Math.toRadians(357.528 + 0.9856003 * g)
        val ecl = l + Math.toRadians(1.915) * sin(a) + Math.toRadians(0.02) * sin(2 * a); val ob = Math.toRadians(23.439)
        val dec = asin(sin(ob) * sin(ecl)); val ra = atan2(cos(ob) * sin(ecl), cos(ecl))
        val ore = Math.toRadians((280.46062 + 360.98564737 * g + lon) % 360) - ra
        val f = Math.toRadians(lat)
        return Math.toDegrees(asin(sin(f) * sin(dec) + cos(f) * cos(dec) * cos(ore)))
    }
}

/** Cambiare pagina, anche da fuori dell'app. */
object Apri {
    /** Un'app del telefono, mostrata qui. */
    fun telefono(c: Context, p: String) {
        if (p == Preferenze.MAPS || p == Preferenze.WAZE) Preferenze(c).navigatore = p
        Proiezione.apri(p); Stato.pagina.value = "telefono"
    }
    fun home(c: Context, pagina: String? = null) {
        pagina?.let { if ('.' in it) telefono(c, it) else Stato.pagina.value = it }
        c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }
}

fun adesso() = SystemClock.elapsedRealtime()
