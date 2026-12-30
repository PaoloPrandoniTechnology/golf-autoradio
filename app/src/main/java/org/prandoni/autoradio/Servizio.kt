package org.prandoni.autoradio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.Network
import android.net.TrafficStats
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import androidx.core.content.FileProvider
import org.json.JSONObject
import org.prandoni.comune.Canale
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Calendar
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** La radio si è accesa da zero, o l'app è stata aggiornata. */
class Accensione : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        // il primo segnale dell'avvio serve solo a far partire il processo, e con lui la ricerca del telefono ([Radio.parti]); l'app si apre col segnale di fine avvio
        if (i.action == Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        (c.applicationContext as? Radio)?.parti()
        // aggiornata: si riapre da sola anche se non è la schermata iniziale della radio
        Servizio.avvia(c, if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) "aggiornata" else "accensione")
    }
}

/**
 * Nelle soste lunghe la radio chiude la Golf a forza, e un'app chiusa così non riceve più segnali. Chi ha l'accesso alle notifiche però Android lo
 * ricollega da solo dopo 10 s, e con questo servizio riparte tutta l'app ([Radio.parti]). Le notifiche non le guarda.
 */
class Sveglia : android.service.notification.NotificationListenerService()

/**
 * Sempre vivo: cerca il telefono (è lui che dà internet, quindi è la porta della rete), tiene il canale, mostra pulsante flottante e avvisi,
 * e quando la radio si risveglia apre quello che si è scelto (di solito il Google Maps del telefono).
 */
class Servizio : Service() {
    companion object {
        private val coda = LinkedBlockingQueue<JSONObject>(100)
        @Volatile private var vivo: Servizio? = null
        @Volatile private var sentito = 0L
        private val h = Handler(Looper.getMainLooper())

        fun avvia(c: Context, motivo: String? = null) {
            val i = Intent(c, Servizio::class.java).putExtra("motivo", motivo)
            try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i) } catch (_: Exception) {}   // ci pensa la schermata, quando si apre
        }

        /** Manda un messaggio al telefono; perso se non è collegato (i comandi vecchi non devono partire dopo). Fila piena: via il più vecchio, non l'ultimo (un dito alzato perso lascerebbe il dito premuto). */
        fun manda(m: JSONObject) { if (Stato.legame.value == Legame.COLLEGATO) while (!coda.offer(m)) coda.poll() }
        fun musica(a: String, vararg x: Pair<String, Any>) = manda(JSONObject().put("t", "musica").put("a", a).apply { x.forEach { (k, v) -> put(k, v) } })
        fun casa(nome: String) = when {
            Stato.legame.value != Legame.COLLEGATO -> esito("Telefono non collegato", false)
            // il telefono si fa vivo ogni secondo: se tace, il comando partirebbe chissà quando
            adesso() - sentito > 3000 -> esito("Il telefono non risponde: riprova tra poco", false)
            else -> { esito("Comando inviato…", true); manda(JSONObject().put("t", "casa").put("nome", nome)) }
        }
        /** Un comando per Auto OBD (nuovo viaggio, leggi i guasti): risponde lui con l'esito. */
        fun ordine(t: String) = when {
            Stato.legame.value != Legame.COLLEGATO -> esito("Telefono non collegato", false)
            adesso() - sentito > 3000 -> esito("Il telefono non risponde: riprova tra poco", false)
            else -> manda(JSONObject().put("t", t))
        }
        fun leggi(a: Avviso) = manda(JSONObject().put("t", "leggi").put("testo", "${a.da}. ${a.testo}"))
        fun diario(m: String) = if (Stato.legame.value == Legame.COLLEGATO) manda(JSONObject().put("t", "log").put("m", m)) else Registro.tieni(m)
        fun esito(t: String, ok: Boolean) { Stato.esito.value = t to ok }

        /** Banda e qualità del Wi-Fi, per il diario. */
        fun wifi(): String = vivo?.wm()?.connectionInfo?.let { "Wi-Fi ${it.frequency} MHz, ${it.linkSpeed} Mbit/s, segnale ${it.rssi}" } ?: ""

        fun abbina() { vivo?.abbinaOra() }
        /** Chiede al telefono la Golf nuova; se smette di arrivare per 20 s la barra si azzera ([orologio]). */
        fun aggiorna() { ultimoPezzo = adesso(); Stato.scarico.value = 0f; manda(JSONObject().put("t", "apk")) }
        @Volatile private var ultimoPezzo = 0L
        fun ricollega() { Thread { try { vivo?.canale?.close() } catch (_: Exception) {} }.start() }
        /** La Home è davanti: il pulsante flottante non serve. */
        fun davanti(si: Boolean) { h.post { vivo?.sopra?.home(si) } }
        fun aggiornaPulsante() { h.post { vivo?.sopra?.aggiorna() } }
    }

    private lateinit var pref: Preferenze
    private lateinit var sopra: Sopra
    @Volatile private var canale: Canale? = null
    @Volatile private var chiuso = false
    @Volatile private var abbinando = false
    @Volatile private var suono: Suono? = null
    /** I tasti del volante e il nome del brano passano da qui, come per le app musicali della radio. */
    private val tasti by lazy { MediaSession(this, "Golf").apply {
        @Suppress("DEPRECATION") setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() = musica("play"); override fun onPause() = musica("pausa"); override fun onStop() = musica("pausa")
            override fun onSkipToNext() = musica("avanti"); override fun onSkipToPrevious() = musica("indietro")
        }, h)
    } }
    private fun volante() {
        val b = Stato.brano.value
        tasti.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .setState(if (b.suona) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, b.pos, 1f).build())
        tasti.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, b.titolo).putString(MediaMetadata.METADATA_KEY_ARTIST, b.artista).putLong(MediaMetadata.METADATA_KEY_DURATION, b.durata).build())
        tasti.isActive = b.pkg.isNotEmpty()
    }

    private val schermo = object : BroadcastReceiver() {
        var spento = 0L
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_OFF) spento = adesso()
            else if (spento > 0 && adesso() - spento > 60_000) { spento = 0; risveglio("schermo riacceso") }
        }
    }

    override fun onBind(i: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        pref = Preferenze(this); vivo = this
        diario("Golf partita, avvio n. ${Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)} della radio, acceso da ${adesso() / 1000} s di cui ${SystemClock.uptimeMillis() / 1000} sveglia")
        File(cacheDir, "aggiornamento").deleteRecursively()       // la Golf di un aggiornamento finito: installata, non serve più
        sopra = Sopra(this)
        registerReceiver(schermo, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) })
        Thread(::cerca, "telefono").start()
        Thread(::orologio, "orologio").start()
        // dopo una sosta lunga questa radio non manda nessun segnale di avvio: ha chiuso la Golf, e che l'auto è ripartita lo dice solo il fatto che la Golf riparte
        // a schermo spento l'auto è ancora ferma: ci si apre quando si riaccende
        if (accesa()) risveglio("Golf ripartita") else schermo.spento = adesso() - 60_001
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("servizio", "Collegamento col telefono", NotificationManager.IMPORTANCE_MIN))
        val apri = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        @Suppress("DEPRECATION") val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "servizio") else Notification.Builder(this)
        startForeground(1, b.setSmallIcon(R.drawable.avviso).setContentTitle("Golf").setContentText("Collegamento col telefono").setContentIntent(apri).setOngoing(true).build())
        i?.getStringExtra("motivo")?.let(::risveglio)
        return START_STICKY
    }

    override fun onDestroy() {
        chiuso = true; vivo = null; unregisterReceiver(schermo)
        ricollega(); sopra.chiudi(); tasti.release()
        super.onDestroy()
    }

    // ---------- accensione ----------

    private fun accesa() = getSystemService(PowerManager::class.java).isInteractive
    private fun sonno() = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()
    private var ultimoRisveglio = -120_000L

    /** Le radio di solito non si spengono: dormono. Lo schermo, l'avvio o un salto del tempo dormito dicono che l'auto è stata riaccesa. */
    @Synchronized private fun risveglio(perche: String) {
        if (adesso() - ultimoRisveglio < 60_000 || !pref.pronta) return
        ultimoRisveglio = adesso()
        android.util.Log.i("Golf", "risveglio: $perche"); diario("risveglio: $perche")
        if (adesso() - sentito > 3000) ricollega()      // il collegamento di prima del sonno è morto: si chiude subito invece di aspettare che se ne accorga
        h.post {
            Apri.home(this, pref.avvio)
        }
    }

    @Suppress("DEPRECATION") private fun misure() = Registro.minuto(this).apply {
        wm().connectionInfo?.let { put("mhz", it.frequency); put("mbit", it.linkSpeed); put("segnale", it.rssi) }
        put("app_telefono", if (Proiezione.davanti) 1 else 0)
    }

    /** Ogni 3 secondi: risveglio, sole, giga usati. */
    private fun orologio() {
        fun byte() = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()
        var giro = 0; var prima = byte(); var dormito = sonno(); var contati = 0L
        while (!chiuso) {
            val s = sonno(); if (s - dormito > 30_000) risveglio("risveglio dal sonno"); dormito = s
            manda(JSONObject().put("t", "eco").put("n", adesso()))
            if (Stato.scarico.value != null && adesso() - ultimoPezzo > 20_000) { fineScarico(); esito("Aggiornamento interrotto: il telefono ha smesso di mandarlo. Riprova", false) }
            if (giro++ % 20 == 0) {
                if (Stato.legame.value == Legame.COLLEGATO) manda(JSONObject().put("t", "misure").put("v", misure()))
                val (la, lo) = Stato.posizione ?: (41.9 to 12.5)
                Stato.giorno.value = Sole.altezza(System.currentTimeMillis(), la, lo) > -1
                val ora = byte(); val mese = Calendar.getInstance().get(Calendar.MONTH)
                if (mese != pref.mese) { pref.mese = mese; pref.traffico = 0 }
                // schermo e audio del telefono non sono internet; shortcut: le intestazioni dei pacchetti stimate al 5 %, da misurare se il conto non torna
                val nostri = ((canale?.passati ?: 0L) + (audio?.passati ?: 0L)) * 21 / 20; if (nostri < contati) contati = 0
                pref.traffico += (ora - prima - (nostri - contati)).coerceAtLeast(0)
                prima = ora; contati = nostri
            }
            try { Thread.sleep(3000) } catch (_: InterruptedException) {}
        }
    }

    // ---------- telefono ----------

    /** Dove chiamare: l'indirizzo scritto a mano, se no la porta della rete di ogni collegamento (Wi-Fi o Bluetooth). */
    private fun dove(): List<Pair<Network?, String>> {
        if (pref.indirizzo.isNotBlank()) return listOf(null to pref.indirizzo.trim())
        val cm = getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION") return cm.allNetworks.flatMap { n ->
            cm.getLinkProperties(n)?.routes.orEmpty().filter { it.isDefaultRoute }
                .mapNotNull { r -> r.gateway?.takeIf { it is Inet4Address && !it.isAnyLocalAddress }?.hostAddress?.let { n to it } }
        }
    }

    private fun apri(n: Network?, ip: String): Socket = (n?.socketFactory?.createSocket() ?: Socket()).also {
        try { it.connect(InetSocketAddress(ip, Canale.PORTA), 3000) } catch (e: Exception) { it.close(); throw e }
    }

    private fun cerca() {
        while (!chiuso) {
            if (abbinando) { try { Thread.sleep(500) } catch (_: InterruptedException) {}; continue }
            accendiWifi()
            val posti = try { dove() } catch (_: Exception) { emptyList() }
            val k = pref.chiave
            if (posti.isEmpty() != senzaRete) { senzaRete = posti.isEmpty(); diario(if (senzaRete) "senza rete: ${statoWifi()}" else "rete trovata: ${wifi()}") }
            Stato.legame.value = if (k == null) Legame.DA_ABBINARE else if (posti.isEmpty()) Legame.SENZA_RETE else Legame.CERCO
            if (k != null) for ((n, ip) in posti) {
                var collegato = false; val via = adesso()
                try { apri(n, ip).use { s -> val c = Canale.chiama(s, k); collegato = true; parla(c) { Canale.chiama(apri(n, ip), k, Canale.SOLO_AUDIO) } } }
                catch (e: Exception) { caduta = "$e"; Stato.problema.value = (e as? Canale.Rifiutato)?.message ?: "" }
                finally { canale = null }
                if (collegato) { Stato.legame.value = Legame.CERCO; persa = adesso(); diario("collegamento perso dopo ${(persa - via) / 1000} s: $caduta; ${statoWifi()}"); Stato.scollegato(); volante(); h.post { sopra.aggiorna() }; break }      // senza telefono i tasti del volante tornano alle altre app della radio
            }
            try { Thread.sleep(if (posti.isEmpty()) 500 else 2500) } catch (_: InterruptedException) {}        // appena c'è la rete si chiama
        }
    }

    private var senzaRete = false; private var caduta = ""; private var persa = adesso()
    private fun statoWifi() = "Wi-Fi ${if (wm().isWifiEnabled) "acceso" else "spento"}, ${wifi()}"
    private fun wm() = applicationContext.getSystemService(WifiManager::class.java)
    private var provato = -60_000L; private var notaWifi = ""

    /** Il Wi-Fi spento si accende da solo. Di solito è spento perché la radio tiene la propria rete per Android Auto: finché c'è quella, Android non lo lascia accendere. */
    private fun accendiWifi() {
        val w = wm(); if (adesso() - provato < 5000 || !accesa()) return        // a schermo spento la radio sta andando a dormire: il Wi-Fi resta com'è
        @Suppress("DEPRECATION") if (w.isWifiEnabled) {
            // da sola la radio cerca le reti sempre più di rado, anche ogni tre minuti: l'hotspot del telefono può essersi acceso adesso. Sempre ogni 5 s,
            // non solo dopo un risveglio: dopo una sosta breve la Golf è ancora viva e nessuno le dice che l'auto è ripartita
            if (w.connectionInfo?.networkId == -1) { provato = adesso(); w.reconnect() }
            return
        }
        provato = adesso()
        val sua = try { WifiManager::class.java.getMethod("isWifiApEnabled").invoke(w) == true } catch (_: Exception) { false }
        val tolta = if (!sua) "" else try {
            ConnectivityManager::class.java.getMethod("stopTethering", Int::class.java).invoke(getSystemService(ConnectivityManager::class.java), 0); Thread.sleep(1500); ", spenta la rete della radio"
        } catch (e: Exception) { ", rete della radio non spenta: ${(e as? java.lang.reflect.InvocationTargetException)?.targetException ?: e}" }
        @Suppress("DEPRECATION") val ok = w.setWifiEnabled(true)
        notaWifi = "Wi-Fi acceso dall'app: ${if (ok) "sì" else "no"}$tolta"; android.util.Log.i("Golf", notaWifi)
    }

    @Volatile private var audio: Canale? = null
    private var apriAudio: (() -> Canale)? = null
    /** L'audio viaggia su un collegamento a parte, aperto quando il telefono dice di saperlo fare. */
    private fun ascoltaAudio(c: Canale, s: Suono) {
        val apri = apriAudio ?: return; apriAudio = null
        Thread({
            var pausa = 1000L
            while (canale === c) {
                try { apri().use { a -> audio = a; pausa = 1000L; while (canale === c) a.leggi(s::audio) } }
                catch (e: Exception) { if (canale === c && pausa == 1000L) diario("audio del telefono interrotto: $e"); pausa = minOf(pausa * 2, 30_000L) }
                try { Thread.sleep(pausa) } catch (_: InterruptedException) {}
            }
        }, "telefono-audio").start()
    }

    private fun parla(c: Canale, versoAudio: () -> Canale) {
        canale = c; coda.clear(); Stato.problema.value = ""; Stato.legame.value = Legame.COLLEGATO
        h.post { sopra.aggiorna() }
        diario("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), app ${BuildConfig.VERSION_NAME}")
        diario("collegata dopo ${(adesso() - persa) / 1000} s" + (adesso() - ultimoRisveglio).let { if (it < 600_000) ", ${it / 1000} s dopo il risveglio" else "" })
        Registro.tenute().forEach { diario("prima: $it") }
        if (notaWifi.isNotEmpty()) { diario(notaWifi); notaWifi = "" }
        diario(wifi())
        if (pref.soste != BuildConfig.VERSION_CODE) { pref.soste = BuildConfig.VERSION_CODE; Thread { Soste.racconta(this) }.start() }
        @Suppress("DEPRECATION") val sveglio = wm().createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "golf").apply { acquire() }      // se no il Wi-Fi sonnecchia tra un pacchetto e l'altro
        apriAudio = versoAudio
        Proiezione.chiedi()
        val s = Suono(this); suono = s
        val scrive = Thread({
            try { while (true) c.invia(coda.poll(4, TimeUnit.SECONDS) ?: JSONObject().put("t", "ping")) } catch (_: Exception) {} finally { try { c.close() } catch (_: Exception) {} }
        }, "telefono-scrive").apply { start() }
        var saltati = 0
        try { while (!chiuso) {
            // un messaggio sbagliato o di una versione diversa del telefono salta da solo: il collegamento resta su
            val m = try { c.leggi { b -> if (b[0] == Canale.VIDEO) Proiezione.video(b) } } catch (e: org.json.JSONException) { if (saltati++ < 20) diario("messaggio illeggibile saltato: $e"); continue }
            try { ricevi(m) } catch (e: Exception) { if (saltati++ < 20) diario("messaggio ${m.optString("t")} saltato: $e") }
        } }
        finally { scrive.interrupt(); fineScarico(); suono = null; s.chiudi(); canale = null; try { audio?.close() } catch (_: Exception) {}; audio = null; sveglio.release() }
    }

    private fun ricevi(m: JSONObject) {
        when (m.optString("t")) {
            "vivo" -> { sentito = adesso(); Stato.chiamata = m.optBoolean("chiamata"); Stato.vivo.value = Messaggi.vivo(m) }
            "gps" -> if (m.has("lat") && m.has("lon")) Stato.posizione = m.getDouble("lat") to m.getDouble("lon")
            "musica" -> { val prima = Stato.brano.value.suona; Stato.brano.value = Messaggi.brano(m, adesso()); if (!prima && Stato.brano.value.suona) h.post { suono?.prendi() }; volante() }
            "copertina" -> Stato.copertina.value = Stato.immagine(m.optString("jpg"))
            "telefono" -> Stato.telefono.value = Messaggi.app(m) { Stato.immagine(it) }
            "schermo" -> if (!m.optBoolean("fine")) Proiezione.guaio.value = m.optString("no") else if (Stato.pagina.value == "telefono") Stato.pagina.value = "app" else Proiezione.guaio.value = "Il navigatore è stato chiuso"
            "aperte" -> Stato.aperte.value = Messaggi.aperte(m).also { Proiezione.davanti(it.firstOrNull()?.pkg) }
            "viaggio" -> if (m.optLong("inizio") != 0L) Stato.viaggio.value = m
                else Stato.percorsoOra.value = Messaggi.punti(m)
            "app" -> Stato.app.value = Messaggi.app(m)
            "elenco" -> Stato.elenco.value = Messaggi.elenco(m)
            "info" -> { Stato.info.value = Messaggi.info(m, Stato.info.value); if (m.has("audio")) canale?.let { c -> suono?.let { ascoltaAudio(c, it) } } }
            "dati" -> Stato.info.value = Messaggi.dati(m, Stato.info.value)
            "rifornimenti" -> Stato.rifornimenti.value = Messaggi.rifornimenti(m)
            "foto" -> Stato.foto.value = m.optLong("quando") to Stato.immagine(m.optString("jpg"), 1024)
            "eco" -> if (m.has("n")) Registro.eco((adesso() - m.getLong("n")).toDouble())
            "esito" -> esito(m.optString("testo"), m.optBoolean("ok"))
            "avviso" -> if (pref.avvisi) {
                val a = Avviso(m.optString("app"), m.optString("da"), m.optString("testo"), m.optBoolean("messaggio"))
                h.post { sopra.avviso(a) }
                if (pref.leggiDaSola && a.messaggio) leggi(a)
            }
            "apk" -> pezzo(m)
        }
    }

    private fun abbinaOra() {
        if (abbinando) return
        abbinando = true; Stato.problema.value = ""
        Thread({
            try {
                val posti = dove(); if (posti.isEmpty()) throw IOException("La radio non ha rete: collega il Wi-Fi all'hotspot del telefono")
                var ultimo: Exception? = null
                for ((n, ip) in posti) try { apri(n, ip).use { s -> pref.chiave = Canale.abbina(s) { Stato.numero.value = it } }; ultimo = null; break } catch (e: Exception) { ultimo = e }
                ultimo?.let { throw if (it is Canale.Rifiutato) it else IOException("Telefono non trovato: in Auto OBD apri Impostazioni, App dell'autoradio, Abbina la radio", it) }
                esito("Radio abbinata", true)
            } catch (e: Exception) { Stato.problema.value = e.message ?: "$e" }
            finally { Stato.numero.value = null; abbinando = false }
        }, "abbina").start()
    }

    // ---------- aggiornamento dell'app dal telefono ----------

    private var arrivo: File? = null

    private fun pezzo(m: JSONObject) {
        val da = m.getInt("da"); val tot = m.getInt("tot")
        if (da == 0) arrivo = File(cacheDir, "aggiornamento/golf.apk").apply { parentFile!!.mkdirs(); delete() }
        val f = arrivo ?: return
        if (f.length() != da.toLong()) { fineScarico(); return esito("Aggiornamento interrotto, riprova", false) }
        f.appendBytes(Base64.decode(m.getString("b"), Base64.DEFAULT))
        ultimoPezzo = adesso(); Stato.scarico.value = f.length().toFloat() / tot
        if (f.length() < tot) return
        fineScarico()
        // prima di chiedere l'installazione: dev'essere la Golf, e più nuova di questa (la firma la controlla Android)
        val pi = packageManager.getPackageArchiveInfo(f.path, 0)
        @Suppress("DEPRECATION") val v = pi?.let { if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() } ?: 0L
        if (pi?.packageName != packageName || v <= BuildConfig.VERSION_CODE) { f.delete(); diario("aggiornamento scartato: ${pi?.packageName} $v"); return esito("Il file arrivato non è una Golf più nuova: aggiornamento annullato", false) }
        val u = FileProvider.getUriForFile(this, "$packageName.file", f)     // Android controlla che la firma sia la stessa
        startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/vnd.android.package-archive").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
    private fun fineScarico() { arrivo = null; Stato.scarico.value = null }
}

fun puoStareSopra(c: Context) = Settings.canDrawOverlays(c)
