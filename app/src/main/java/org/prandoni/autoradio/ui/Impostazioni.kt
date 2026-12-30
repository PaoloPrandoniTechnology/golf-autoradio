package org.prandoni.autoradio.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.prandoni.autoradio.*
import java.util.Locale

private fun vai(a: MainActivity, vararg i: Intent) {
    for (x in i) try { a.startActivity(x); return } catch (_: Exception) {}
    Servizio.esito("Questa radio non ha la pagina: cercala nelle impostazioni di Android", false)
}
private fun mio(a: Context) = Uri.parse("package:${a.packageName}")
private fun chiediSopra(a: MainActivity) = vai(a, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, mio(a)), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, mio(a)))
private fun chiediWifi(a: MainActivity) = vai(a, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, mio(a)), Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS))
private fun senzaRisparmio(a: Context) = a.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(a.packageName)
@SuppressLint("BatteryLife") private fun chiediBatteria(a: MainActivity) = vai(a, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, mio(a)), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
private fun ripartira(a: Context) = Settings.Secure.getString(a.contentResolver, "enabled_notification_listeners").orEmpty().split(':').any { it.startsWith("${a.packageName}/") }
private fun chiediRipartenza(a: MainActivity) = vai(a, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), Intent(Settings.ACTION_SETTINGS))
private fun eHome(a: Context) = a.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == a.packageName
private fun chiediHome(a: MainActivity) = vai(a, Intent(Settings.ACTION_HOME_SETTINGS), Intent(Settings.ACTION_SETTINGS))

/** Le cose da fare una volta sola, appena installata. */
@Composable
fun Preparazione(a: MainActivity, fine: () -> Unit) = Row(Modifier.fillMaxSize()) {
    orologio(1000)                                               // i permessi si danno fuori dall'app: si rileggono
    val legame by Stato.legame.collectAsStateWithLifecycle()
    Piano(Modifier.weight(0.75f).fillMaxHeight()) {
        Column(Modifier.align(Alignment.CenterStart).padding(36.dp), Arrangement.spacedBy(16.dp)) {
            Text("Prepariamo la Golf", fontSize = T.TITOLO.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold)
            Nota("Si fa una volta, da fermi. Poi, quando sali, la radio si collega al telefono, riparte la musica e si apre Google Maps, quello del telefono.", righe = 8)
            Pulsante(if (abbinata(a)) "Inizia" else "Inizia senza telefono", principale = abbinata(a), onClick = fine)
        }
    }
    Spacer(Modifier.width(8.dp))
    Piano(Modifier.weight(1f).fillMaxHeight()) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(30.dp, 20.dp)) {
            Passo("Stare sopra le altre app", "Serve agli avvisi e al pulsante per tornare qui dalle app della radio.", puoStareSopra(a)) { chiediSopra(a) }
            Passo("Accendere il Wi-Fi da sola", "Spegne la rete che la radio crea per Android Auto e accende il Wi-Fi: in quella pagina attiva l'interruttore.", Settings.System.canWrite(a)) { chiediWifi(a) }
            Passo("Restare sempre attiva", "Senza, Android può chiudere il collegamento col telefono.", senzaRisparmio(a)) { chiediBatteria(a) }
            Passo("Ripartire da sola dopo una sosta", "Nelle soste lunghe la radio chiude la Golf. Con l'accesso alle notifiche Android la riapre: attiva Golf e torna indietro. Le notifiche non le legge.", ripartira(a)) { chiediRipartenza(a) }
            Passo("Schermata iniziale", "Facoltativo: il tasto Home della radio apre questa app.", eHome(a)) { chiediHome(a) }
            Passo("Telefono", if (legame == Legame.SENZA_RETE) "Prima collega il Wi-Fi della radio all'hotspot del telefono." else "Sul telefono: Auto OBD, Impostazioni, App dell'autoradio, Abbina la radio. Poi tocca Abbina qui.", abbinata(a), "Abbina") { Servizio.abbina() }
            Abbinamento()
        }
    }
}

private fun abbinata(a: MainActivity) = a.pref.chiave != null

@Composable
private fun Passo(t: String, sotto: String, fatto: Boolean, azione: String = "Apri", fai: () -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(if (fatto) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (fatto) "Fatto" else "Da fare", Modifier.size(34.dp), tint = if (fatto) C.verde else C.tenue)
    Column(Modifier.weight(1f).padding(horizontal = 18.dp)) { Text(t, fontWeight = FontWeight.Medium); Nota(sotto) }
    if (!fatto) Pulsante(azione, principale = false, onClick = fai)
}

/** Numero da confrontare e, se è andata male, perché. */
@Composable
private fun Abbinamento() {
    val numero by Stato.numero.collectAsStateWithLifecycle()
    val guaio by Stato.problema.collectAsStateWithLifecycle()
    numero?.let {
        Column(Modifier.fillMaxWidth().background(C.alto).padding(24.dp, 16.dp)) {
            Text("${it.take(3)} ${it.drop(3)}", style = Cifre, fontSize = 56.sp, lineHeight = 64.sp, fontWeight = FontWeight.Light)
            Nota("Se sul telefono c'è lo stesso numero, conferma lì.")
        }
    }
    if (numero == null && guaio.isNotEmpty()) Nota(guaio.replaceFirstChar { it.uppercase() }, Modifier.padding(vertical = 8.dp), C.ambra)
}

private val Gruppi = listOf("Telefono", "Accensione", "Aspetto", "Avvisi", "Casa", "Esame", "App")

@Composable
fun Imposta(a: MainActivity, tema: (Int) -> Unit, rifai: () -> Unit) = Row(Modifier.fillMaxSize()) {
    val info by Stato.info.collectAsStateWithLifecycle()
    val nuova = info.apk > BuildConfig.VERSION_CODE
    var g by rememberSaveable { mutableStateOf(if (nuova) Gruppi.lastIndex else 0) }       // col pallino della versione nuova si arriva dritti al tasto Aggiorna
    Piano(Modifier.width(220.dp).fillMaxHeight()) {
        Column {
            Gruppi.forEachIndexed { i, n ->
                Box(Modifier.fillMaxWidth().weight(1f).background(if (i == g) C.alto else C.piano).clickable(role = Role.Tab) { g = i }, Alignment.CenterStart) { if (i == g) Box(Modifier.width(5.dp).fillMaxHeight(0.6f).clip(Tondo).background(C.luce)); UnaRiga(n, T.TESTO, Modifier.padding(start = 24.dp), colore = if (i == g) C.testo else C.tenue, peso = if (i == g) FontWeight.SemiBold else FontWeight.Normal)
                    if (i == Gruppi.lastIndex && nuova) Box(Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).size(14.dp).clip(Tondo).background(C.luce)) }
            }
        }
    }
    Spacer(Modifier.width(8.dp))
    Piano(Modifier.weight(1f).fillMaxHeight()) {
        key(g) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(30.dp, 22.dp), Arrangement.spacedBy(12.dp)) {
                when (g) { 0 -> Telefono(a); 1 -> AllAccensione(a); 2 -> Aspetto(a, tema); 3 -> Avvisi(a); 4 -> CasaImposta(a); 5 -> Esame(a); else -> Applicazione(a, rifai) }
            }
        }
    }
}

@Composable
private fun interruttore(titolo: String, sotto: String, inizio: Boolean, salva: (Boolean) -> Unit) {
    var v by remember { mutableStateOf(inizio) }
    Interruttore(titolo, sotto, v) { v = it; salva(it) }
}

@Composable
private fun Campo(nome: String, inizio: String, salva: (String) -> Unit) {
    var t by remember { mutableStateOf(inizio) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(t, { t = it }, Modifier.weight(1f), label = { Text(nome, fontSize = T.PICCOLO.sp) }, singleLine = true, textStyle = LocalTextStyle.current)
        Spacer(Modifier.width(12.dp)); Pulsante("Salva", principale = false) { salva(t.trim().trimEnd('/')); Servizio.esito("Salvato", true) }
    }
}

@Composable
private fun Telefono(a: MainActivity) {
    val legame by Stato.legame.collectAsStateWithLifecycle()
    val info by Stato.info.collectAsStateWithLifecycle()
    var abbinata by remember(legame) { mutableStateOf(abbinata(a)) }
    Titolo("Telefono")
    RigaValore("Collegamento", when (legame) { Legame.COLLEGATO -> "attivo, Auto OBD ${info.app}"; Legame.SENZA_RETE -> "la radio non ha rete"; Legame.CERCO -> "cerco il telefono"; Legame.DA_ABBINARE -> "da abbinare" },
        if (legame == Legame.COLLEGATO) C.verde else C.ambra)
    RigaValore("Internet usato questo mese", "%.1f GB".format(Locale.ITALY, a.pref.traffico / 1e9))
    Abbinamento()
    Nota("Sul telefono apri Auto OBD, Impostazioni, App dell'autoradio e tocca Abbina la radio. Poi tocca Abbina qui.")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Pulsante("Abbina", principale = !abbinata) { Servizio.abbina() }
        Pulsante("Wi-Fi", principale = false) { vai(a, Intent(Settings.ACTION_WIFI_SETTINGS)) }
        if (abbinata) {
            var sicuro by remember { mutableStateOf(false) }          // due tocchi: per riabbinare serve il telefono in mano
            LaunchedEffect(sicuro) { if (sicuro) { kotlinx.coroutines.delay(6000); sicuro = false } }
            Pulsante(if (sicuro) "Conferma: dimentica" else "Dimentica il telefono", principale = false) { if (!sicuro) sicuro = true else { a.pref.chiave = null; abbinata = false; sicuro = false; Servizio.ricollega() } }
        }
    }
    Nota("La radio trova il telefono da sola quando è lui a darle internet. Scrivi un indirizzo solo se usano tutti e due un altro Wi-Fi.", Modifier.padding(top = 12.dp))
    Campo("Indirizzo del telefono (di solito vuoto)", a.pref.indirizzo) { a.pref.indirizzo = it; Servizio.ricollega() }
}

@Composable
private fun AllAccensione(a: MainActivity) {
    Titolo("Quando accendi l'auto")
    val scelte = listOf(Preferenze.MAPS to "Google Maps", Preferenze.WAZE to "Waze", "home" to "Home", "golf" to "Plancia", "casa" to "Casa")
    var v by remember { mutableStateOf(a.pref.avvio) }
    Nota("Cosa si apre per primo")
    for (r in scelte.chunked(3)) Scelte(r.map { it.second }, r.indexOfFirst { it.first == v }, Modifier.fillMaxWidth()) { v = r[it].first; a.pref.avvio = v }
    Nota("Google Maps e Waze sono quelli del telefono.")
    interruttore("Pulsante per tornare alla Home", "Compare sopra le app della radio, se ne apri una; si sposta trascinandolo in su o in giù.", a.pref.pulsante) { a.pref.pulsante = it; Servizio.aggiornaPulsante() }
    if (!puoStareSopra(a)) Pulsante("Permetti di stare sopra le altre app") { chiediSopra(a) }
    if (!ripartira(a)) { Pulsante("Riparti da sola dopo una sosta") { chiediRipartenza(a) }; Nota("Nelle soste lunghe la radio chiude la Golf: con l'accesso alle notifiche Android la riapre.") }
    Pulsante("Scegli la schermata iniziale della radio", principale = false) { chiediHome(a) }
    Nota("Quale musica riparte, e dopo quanto, si sceglie sul telefono: Auto OBD, Impostazioni, App dell'autoradio.")
}

@Composable
private fun Aspetto(a: MainActivity, tema: (Int) -> Unit) {
    Titolo("Aspetto")
    var t by remember { mutableStateOf(a.pref.tema) }
    Scelte(listOf("Segue il sole", "Scuro", "Chiaro"), t, Modifier.fillMaxWidth()) { t = it; a.pref.tema = it; tema(it) }
    interruttore("Schermo pieno", "Nasconde le barre di Android; tornano trascinando dal bordo.", a.pref.pieno) { a.pref.pieno = it; a.pieno() }
}

@Composable
private fun Avvisi(a: MainActivity) {
    Titolo("Avvisi")
    interruttore("Mostra messaggi e avvisi", "Messaggi, Home Assistant e allarmi della Golf, sopra qualunque app.", a.pref.avvisi) { a.pref.avvisi = it }
    interruttore("Leggi da sola i messaggi", "La voce del telefono li legge appena arrivano.", a.pref.leggiDaSola) { a.pref.leggiDaSola = it }
}

@Composable
private fun CasaImposta(a: MainActivity) {
    Titolo("Home Assistant")
    Nota("Si entra una volta sola, nella pagina Casa, col tuo utente di Home Assistant: la radio ricorda l'accesso anche dopo averla spenta.")
    Campo("Indirizzo", a.pref.casa) { if (it.startsWith("https://")) a.pref.casa = it else Servizio.esito("L'indirizzo deve cominciare con https://", false) }
}

/** Com'è fatta davvero la radio: le schede dei venditori spesso non dicono il vero. Il risultato va anche nel diario del telefono. */
@Composable
private fun Esame(a: MainActivity) {
    var l by remember { mutableStateOf(esame(a)) }
    LaunchedEffect(Unit) { l.chunked(5).forEach { g -> Servizio.diario("esame: " + g.joinToString("; ") { "${it.first} ${it.second}" }) } }
    Titolo("Esame della radio")
    for ((n, v, ok) in l) RigaValore(n, v, if (ok) C.testo else C.ambra)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Pulsante("Ripeti") { l = esame(a) }
        if (a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            Pulsante("Controlla anche il GPS", principale = false) { ActivityCompat.requestPermissions(a, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1) }
    }
}

private fun versione(c: Context, p: String) = try { c.packageManager.getPackageInfo(p, 0).versionName } catch (_: Exception) { null }

@SuppressLint("MissingPermission")
private fun esame(a: MainActivity): List<Triple<String, String, Boolean>> {
    val am = a.getSystemService(ActivityManager::class.java); val mem = ActivityManager.MemoryInfo().also(am::getMemoryInfo); val m = android.util.DisplayMetrics()
    @Suppress("DEPRECATION") a.windowManager.defaultDisplay.getRealMetrics(m)
    val web = (if (Build.VERSION.SDK_INT >= 26) android.webkit.WebView.getCurrentWebViewPackage()?.versionName else versione(a, "com.google.android.webview") ?: versione(a, "com.android.webview")) ?: "assente"
    val lm = a.getSystemService(LocationManager::class.java)
    val gps = LocationManager.GPS_PROVIDER in lm.allProviders
    val punto = try { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { "ultimo punto ${(System.currentTimeMillis() - it.time) / 60000} min fa, precisione ${it.accuracy.toInt()} m" } ?: "presente, nessun punto ancora" } catch (_: SecurityException) { "presente" }
    val gl = am.deviceConfigurationInfo.glEsVersion
    fun app(n: String, p: String) = Triple(n, versione(a, p) ?: "non installata", versione(a, p) != null)
    return listOf(
        Triple("Modello", "${Build.MANUFACTURER} ${Build.MODEL}", true),
        Triple("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", Build.VERSION.SDK_INT >= 26),
        Triple("Processore", "${Build.HARDWARE}, ${Runtime.getRuntime().availableProcessors()} core, ${Build.SUPPORTED_ABIS.first()}", true),
        Triple("App compilata", a.pref.esitoCompila.let { if (it == "Success") "sì, veloce" else it.ifEmpty { "non ancora" } }, a.pref.esitoCompila == "Success"),
        Triple("Memoria", "%.1f GB, liberi %.1f".format(Locale.ITALY, mem.totalMem / 1e9, mem.availMem / 1e9), mem.totalMem > 1.7e9),
        Triple("Schermo", "${m.widthPixels}×${m.heightPixels}, ${m.densityDpi} dpi", true),
        Triple("Grafica", "OpenGL ES $gl", gl.startsWith("3")),
        Triple("Motore delle pagine web", web, (web.substringBefore('.').toIntOrNull() ?: 0) >= 80),
        Triple("GPS", if (gps) punto else "assente: si usa quello del telefono", true),
        app("Google Play Services", "com.google.android.gms"), app("Play Store", "com.android.vending"),
        Triple("Wi-Fi", Servizio.wifi(), true),
        Triple("Accende il Wi-Fi da sola", if (Settings.System.canWrite(a)) "sì" else "da permettere", Settings.System.canWrite(a)),
        Triple("Sopra le altre app", if (puoStareSopra(a)) "permesso" else "da permettere", puoStareSopra(a)),
        Triple("Riparte da sola dopo una sosta", if (ripartira(a)) "sì" else "da permettere", ripartira(a)),
        Triple("Sempre attiva", if (senzaRisparmio(a)) "sì" else "da permettere", senzaRisparmio(a)))
}

/** Chiede al telefono la Golf nuova (viaggia dentro Auto OBD); alla fine Android chiede di confermare l'installazione. */
fun aggiornaGolf(a: MainActivity) {
    if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) vai(a, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, mio(a)))
    else Servizio.aggiorna()
}

@Composable
private fun Applicazione(a: MainActivity, rifai: () -> Unit) {
    val info by Stato.info.collectAsStateWithLifecycle()
    val scarico by Stato.scarico.collectAsStateWithLifecycle()
    Titolo("App Golf")
    RigaValore("Versione", BuildConfig.VERSION_NAME)
    val nuova = info.apk > BuildConfig.VERSION_CODE
    Nota(if (nuova) "Il telefono ha una versione più nuova: tocca Aggiorna, meglio da fermo, poi Installa." else "Gli aggiornamenti arrivano insieme a quelli di Auto OBD, dal telefono.")
    if (nuova) Pulsante("Aggiorna", attivo = scarico == null) { aggiornaGolf(a) }
    scarico?.let { LinearProgressIndicator({ it }, Modifier.fillMaxWidth().height(8.dp), color = C.luce, trackColor = C.alto) }
    Pulsante("Rivedi la preparazione", principale = false, onClick = rifai)
    Pulsante("Impostazioni di Android", principale = false) { vai(a, Intent(Settings.ACTION_SETTINGS)) }
    Nota("Per tornare ad Android Auto: sul telefono, in Auto OBD, spegni Usa l'app Golf in auto.")
}
