package org.prandoni.autoradio.ui

import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.prandoni.autoradio.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Un valore della Golf come lo si legge: "12,4"; "–" se non c'è. */
fun Vivo.mostra(k: String, dec: Int = 0): String = v[k]?.let { "%.${dec}f".format(Locale.ITALY, it) } ?: "–"

/** Altezza della fila in basso: quanto un dito, lo spazio va alla mappa. */
private val Fascia = Dito

/** La mappa (o il viaggio) grande; sotto la fila comune: Viaggio/Mappa vicino alla mano, musica, navigatore, tutto schermo, cancello. */
@Composable
fun HomePagina(a: MainActivity, vivo: Vivo, legame: Legame, telefonoIntero: () -> Unit) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
    val collegato = legame == Legame.COLLEGATO
    var mappa by remember { mutableStateOf(a.pref.mappaInHome) }
    Box(Modifier.weight(1f).fillMaxWidth().clip(Scheda)) {
        if (!collegato) Attesa(a, legame)
        else if (mappa) { remember { Proiezione.app.value = a.pref.navigatore }; Telefono(legame, Modifier.fillMaxSize()) }
        else ViaggioOra(vivo)
        // in basso, sopra la fila dei tasti: in alto coprirebbe la svolta di Maps
        vivo.allarmi.firstOrNull()?.let {
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(C.rosso).padding(20.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Warning, null, Modifier.size(32.dp), tint = Color.White); UnaRiga(it, T.VALORE, Modifier.padding(start = 14.dp), Color.White, FontWeight.SemiBold)
            }
        }
    }
    val app by Stato.telefono.collectAsStateWithLifecycle()
    val mostrata by Proiezione.app.collectAsStateWithLifecycle()
    // il tasto porta all'altro navigatore rispetto a quello che si vede davvero (Waze aperto dall'elenco App compreso)
    val altro = if (mostrata.ifEmpty { a.pref.navigatore } == Preferenze.WAZE) Preferenze.MAPS else Preferenze.WAZE
    Fila(collegato, {
        if (collegato) Scorciatoia(if (mappa) "Viaggio" else "Mappa", if (mappa) Icons.Rounded.Route else Icons.Rounded.Map, true) { mappa = !mappa; a.pref.mappaInHome = mappa }
    }) {
        if (mappa && app.any { it.pkg == altro }) Scorciatoia(if (altro == Preferenze.WAZE) "Waze" else "Maps", Icons.Rounded.Navigation, collegato) { a.pref.navigatore = altro; Proiezione.apri(altro) }
        if (mappa) Scorciatoia("Intero", Icons.Rounded.Fullscreen, collegato, telefonoIntero)
    }
}

/** La fila in fondo, uguale in ogni pagina: [prima] vicino alla mano, la musica, [dopo] le scorciatoie della pagina, il cancello sempre ultimo. */
@Composable
fun Fila(collegato: Boolean, prima: @Composable RowScope.() -> Unit = {}, dopo: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().height(Fascia), Arrangement.spacedBy(8.dp)) {
    prima()
    Limite()
    MusicaHome(Modifier.weight(1f).fillMaxHeight())
    dopo()
    Piano(Modifier.width(196.dp).fillMaxHeight()) { TieniPremuto("Cancello", Icons.Rounded.Garage, Modifier.fillMaxSize(), collegato) { Servizio.casa("cancello") } }
}

/** Il limite di velocità del tratto, come il cartello; c'è solo quando il telefono lo conosce. Dentro diventa ambra se si va oltre di 5 km/h. */
@Composable
private fun Limite() {
    val v by Stato.vivo.collectAsStateWithLifecycle()       // ogni secondo: si ridisegna solo il cartello
    val lim = v.limite?.takeIf { it > 0 } ?: return
    val oltre = (v.v["velocita"] ?: v.v["vel_gps"] ?: 0.0) > lim + 5
    Box(Modifier.fillMaxHeight().aspectRatio(1f).clip(Tondo).background(if (oltre) C.ambra else Color.White).border(7.dp, Color(0xFFD7261E), Tondo)
        .semantics(true) { contentDescription = "Limite $lim chilometri orari" }, Alignment.Center) {
        Text("$lim", style = Cifre, color = Color.Black, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun Dato(nome: String, valore: String, unita: String, m: Modifier = Modifier, colore: Color = C.testo, dim: Int = T.VALORE) = Column(m) {
    UnaRiga(nome, T.PICCOLO, colore = C.tenue)
    Row {
        Text(valore, Modifier.alignByBaseline(), style = Cifre, color = colore, fontSize = dim.sp, lineHeight = (dim * 1.2f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (valore != "–") Text(unita, Modifier.padding(start = 5.dp).alignByBaseline(), color = C.tenue, fontSize = T.PICCOLO.sp, maxLines = 1)
    }
}

@Composable
private fun Scorciatoia(nome: String, icona: ImageVector, attiva: Boolean, onClick: () -> Unit) =
    Piano(Modifier.width(90.dp).fillMaxHeight(), { if (attiva) onClick() else Servizio.esito("Serve il telefono collegato", false) }) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icona, null, Modifier.size(32.dp), tint = if (attiva) C.luce else C.tenue)
            UnaRiga(nome, T.PICCOLO, colore = if (attiva) C.testo else C.tenue, peso = FontWeight.Medium)
        }
    }

/** "18 min", "1 h 05". */
fun durata(min: Double?): String = min?.toInt()?.let { if (it < 60) "$it min" else "%d h %02d".format(it / 60, it % 60) } ?: "–"

/** "oggi alle 18:40", "ieri alle 9:05" o "lun 14 dic": corto, perché il titolo sta su una riga. */
fun quando(t: Long): String {
    fun giorno(ms: Long) = java.util.Calendar.getInstance().apply { timeInMillis = ms }.let { it.get(java.util.Calendar.YEAR) * 400 + it.get(java.util.Calendar.DAY_OF_YEAR) }
    val oggi = giorno(System.currentTimeMillis()); val g = giorno(t)
    val giorni = if (g == oggi) 0L else if (giorno(System.currentTimeMillis() - 86_400_000L) == g) 1L else 2L
    val ora = SimpleDateFormat("H:mm", Locale.ITALY).format(Date(t))
    return when (giorni) { 0L -> "oggi alle $ora"; 1L -> "ieri alle $ora"; else -> SimpleDateFormat("EEE d MMM", Locale.ITALY).format(Date(t)) }
}

/** La cifra in euro dentro il testo del costo del telefono ("4,20 € di cui…"). */
fun euro(testo: String): String? = Regex("""\d+[.,]\d{2}""").find(testo)?.value?.replace('.', ',')

/** Il viaggio in corso, o l'ultimo se l'auto è ferma: mappa del percorso, spesa in grande, quattro numeri e la velocità. */
@Composable
private fun ViaggioOra(x: Vivo) = Piano(Modifier.fillMaxSize(), {
    // il viaggio in corso si guarda nella plancia; da fermi si apre l'ultimo, coi suoi numeri
    if (x.v["km_viaggio"] == null) Stato.apriViaggio.value = Stato.info.value.viaggi.firstOrNull()?.inizio
    Stato.pagina.value = "golf" }) {
    val info by Stato.info.collectAsStateWithLifecycle()
    val ora by Stato.percorsoOra.collectAsStateWithLifecycle()
    val dett by Stato.viaggio.collectAsStateWithLifecycle()
    val inCorso = x.v["km_viaggio"] != null
    val ultimo = info.viaggi.firstOrNull()
    // in viaggio la mappa cresce: ogni 15 s il telefono rimanda il percorso; da fermi si chiede l'ultimo viaggio una volta
    LaunchedEffect(inCorso) { while (inCorso) { Servizio.manda(org.json.JSONObject().put("t", "viaggio").put("inizio", 0)); delay(15_000) } }
    LaunchedEffect(inCorso, ultimo?.inizio) { if (!inCorso && ultimo != null) Servizio.manda(org.json.JSONObject().put("t", "viaggio").put("inizio", ultimo.inizio)) }
    val d = dett?.takeIf { !inCorso && ultimo != null && it.optLong("inizio") == ultimo.inizio && it.optBoolean("ok") }
    val punti = if (inCorso) ora else d?.optJSONArray("p")?.let { p -> (0 until p.length() / 3).map { Triple(p.getDouble(it * 3), p.getDouble(it * 3 + 1), p.getDouble(it * 3 + 2)) } } ?: emptyList()
    fun num(k: String) = d?.takeIf { !it.isNull(k) }?.optDouble(k)?.takeIf { it.isFinite() }
    fun f(v: Double?, dec: Int) = v?.let { "%.${dec}f".format(Locale.ITALY, it) } ?: "–"
    Row(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(20.dp)) {
        Box(Modifier.weight(1.15f).fillMaxHeight().clip(Angoli).background(C.alto)) {
            if (punti.size >= 2) MappaPercorso(punti, emptyList(), Modifier.fillMaxSize())
            else Column(Modifier.align(Alignment.Center).padding(28.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Route, null, Modifier.size(64.dp), tint = C.tenue)
                Nota(if (inCorso) "Il percorso compare qui man mano che il viaggio prosegue." else "Il viaggio comincia da solo col dongle collegato e il quadro acceso.", righe = 3)
            }
            if (!inCorso) Pulsante("Nuovo viaggio", Modifier.align(Alignment.BottomStart).padding(12.dp), Icons.Rounded.PlayArrow) { Servizio.ordine("nuovoViaggio") }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceBetween) {
            val svolta = x.svolta?.metri?.let { m -> (if (x.svolta.dir.endsWith("DESTRA")) "A destra" else if (x.svolta.dir.endsWith("SINISTRA")) "A sinistra" else "Prossima manovra") +
                if (m >= 1000) " tra %.1f km".format(Locale.ITALY, m / 1000.0) else " tra $m m" }
            UnaRiga(svolta ?: if (inCorso) "Viaggio in corso" else if (ultimo != null) "Ultimo viaggio, " + quando(ultimo.inizio) else "Nessun viaggio",
                T.TESTO, peso = FontWeight.SemiBold)
            val spesa = if (inCorso) x.mostra("costo_viaggio", 2) else d?.optString("costo")?.let(::euro) ?: "–"
            Column(Modifier.fillMaxWidth().clip(Angoli).background(C.blu).padding(20.dp, 10.dp)) {
                UnaRiga("Spesa del viaggio", T.PICCOLO, colore = Color.White.copy(alpha = 0.85f))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(spesa, style = Cifre, color = Color.White, fontSize = T.NUMERO.sp, lineHeight = 68.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(" €", color = Color.White, fontSize = T.TITOLO.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                }
            }
            if (inCorso) {
                val t = durata(x.v["durata_min"])
                Row(Modifier.fillMaxWidth()) {
                    Dato("Distanza", x.mostra("km_viaggio", 1), "km", Modifier.weight(1f)); Dato("Tempo", t.removeSuffix(" min"), if (t.endsWith(" min")) "min" else "", Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth()) {
                    Dato("Consumo", x.mostra("km_l_medio", 1), "km/l", Modifier.weight(1f))
                    Dato("Autonomia", x.mostra("autonomia"), "km", Modifier.weight(1f), colore = if ((x.v["autonomia"] ?: 999.0) < 80) C.ambra else C.testo)
                }
            } else {
                val t = durata(num("durata")?.div(60))
                Row(Modifier.fillMaxWidth()) {
                    Dato("Distanza", ultimo?.let { f(it.km, 1) } ?: "–", "km", Modifier.weight(1f)); Dato("Durata", t.removeSuffix(" min"), if (t.endsWith(" min")) "min" else "", Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth()) {
                    Dato("Consumo", f(ultimo?.kmL, 1), "km/l", Modifier.weight(1f)); Dato("Benzina", f(num("litri"), 1), "litri", Modifier.weight(1f))
                }
            }
            Velocita(punti.map { it.third }, Modifier.fillMaxWidth().height(84.dp))
        }
    }
}

/** La velocità lungo il viaggio, come una linea sotto i numeri; il punto in fondo è adesso. */
@Composable
fun Velocita(v: List<Double>, m: Modifier) = Column(m) {
    UnaRiga(v.maxOrNull()?.let { "Velocità, massima %.0f km/h".format(Locale.ITALY, it) } ?: "Velocità", T.PICCOLO, colore = C.tenue)
    val c = C
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(top = 6.dp)) {
        if (v.size < 2) return@Canvas
        val alto = maxOf(v.max(), 50.0)
        val path = androidx.compose.ui.graphics.Path()
        v.forEachIndexed { i, x -> val px = size.width * i / (v.size - 1); val py = size.height * (1 - (x / alto).toFloat()); if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        val area = androidx.compose.ui.graphics.Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(area, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c.luce.copy(alpha = 0.35f), Color.Transparent)))
        drawPath(path, c.luce, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
    }
}

/** Al centro quando il telefono non c'è: dice cosa manca e come rimediare. */
@Composable
private fun Attesa(a: MainActivity, legame: Legame) = Piano(Modifier.fillMaxSize()) {
    val guaio by Stato.problema.collectAsStateWithLifecycle()
    // a che punto è; i consigli solo se ci mette più del solito, se no salendo in auto si legge un problema che non c'è
    var lungo by remember(legame) { mutableStateOf(false) }
    LaunchedEffect(legame) { delay(25_000); lungo = true }
    Column(Modifier.align(Alignment.CenterStart).padding(40.dp), Arrangement.spacedBy(16.dp)) {
        Titolo(when (legame) { Legame.SENZA_RETE -> "Cerco la rete del telefono…"; Legame.CERCO -> "Rete trovata, mi collego…"; Legame.DA_ABBINARE -> "Telefono da abbinare"; Legame.COLLEGATO -> "" })
        Nota(if (guaio.isNotEmpty()) "Il telefono ha risposto: $guaio." else if (!lungo && legame != Legame.DA_ABBINARE) "Di solito bastano pochi secondi dopo l'accensione." else when (legame) {
            Legame.SENZA_RETE -> "Accendi l'hotspot del telefono: la radio si collega da sola al Wi-Fi che conosce."
            Legame.CERCO -> "Auto OBD non risponde ancora. Parte da sola col Bluetooth dell'auto, oppure si avvia dal telefono."
            Legame.DA_ABBINARE -> "Si fa una volta sola: musica, dati della Golf e avvisi arrivano dal telefono."
            Legame.COLLEGATO -> ""
        })
        if (lungo || legame == Legame.DA_ABBINARE) when (legame) {
            Legame.SENZA_RETE -> Pulsante("Apri il Wi-Fi", icona = Icons.Rounded.Wifi) { try { a.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } catch (_: Exception) {} }
            Legame.COLLEGATO -> {}
            else -> Pulsante("Collegamento col telefono", icona = Icons.Rounded.PhoneAndroid) { Stato.pagina.value = "imposta" }
        }
    }
}

/** La musica in una fila: copertina, brano, comandi, e quanto manca nella linea in fondo. */
@Composable
private fun MusicaHome(m: Modifier) {
    val b by Stato.brano.collectAsStateWithLifecycle()
    val foto by Stato.copertina.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val app by Stato.telefono.collectAsStateWithLifecycle()
    // un tocco porta al player vero: l'app del telefono che suona, se è tra quelle sulla radio; se no la pagina Musica
    Piano(m, { if (app.any { it.pkg == b.pkg }) Apri.telefono(ctx, b.pkg) else Stato.pagina.value = "musica" }) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Copertina(foto, Modifier.fillMaxHeight().aspectRatio(1f))
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp)) {
                RigaAdatta(b.titolo.ifEmpty { b.app.ifEmpty { "Nessun brano" } }, T.TESTO, T.PICCOLO, peso = FontWeight.SemiBold)
                UnaRiga(listOf(b.artista, b.app).firstOrNull { it.isNotEmpty() && it != b.titolo } ?: "", T.PICCOLO, colore = C.tenue)
            }
            Comandi(b, 64, indietro = false)        // nella fila stretta solo play e avanti: il titolo ha più spazio
            Spacer(Modifier.width(6.dp))
        }
        if (b.durata > 0) { val fatto = b.posizione(maxOf(orologio(1000), b.da)).toFloat() / b.durata
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(fatto.coerceIn(0f, 1f)).height(4.dp).background(C.luce)) }
    }
}

/** Indietro, play e avanti; [lato] è il tasto play, gli altri un po' più piccoli. */
@Composable
fun Comandi(b: Brano, lato: Int = 96, indietro: Boolean = true) {
    val altri = Modifier.size((lato * 0.85f).dp)
    if (indietro) Tasto(Icons.Rounded.SkipPrevious, "Precedente", altri, attivo = b.indietro) { Servizio.musica("indietro") }
    Tasto(if (b.suona) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (b.suona) "Pausa" else "Play", Modifier.size(lato.dp), grande = true) { Servizio.musica(if (b.suona) "pausa" else "play") }
    Tasto(Icons.Rounded.SkipNext, "Successivo", altri, attivo = b.avanti) { Servizio.musica("avanti") }
}

@Composable
fun Copertina(foto: Bitmap?, m: Modifier) = Box(m.background(C.alto), Alignment.Center) {
    if (foto != null) Image(remember(foto) { foto.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(0.4f), tint = C.tenue)
}
