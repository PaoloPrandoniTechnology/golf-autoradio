package org.prandoni.autoradio.ui

import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.prandoni.autoradio.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** La Golf: plancia di strumenti da comporre, viaggi, rifornimenti e stato. */
@Composable
fun GolfPagina(a: MainActivity, vivo: Vivo, legame: Legame) = Piano(Modifier.fillMaxSize()) {
    var t by rememberSaveable { mutableStateOf(0) }
    val modifica = remember { mutableStateOf(false) }
    val info by Stato.info.collectAsStateWithLifecycle()
    val chiesto by Stato.apriViaggio.collectAsStateWithLifecycle()
    LaunchedEffect(chiesto) { if (chiesto != null) { t = 1; modifica.value = false } }       // il viaggio toccato nella Home
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp, 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Scelte(listOf("Plancia", "Viaggi", "Rifornimenti", "Stato"), t, Modifier.weight(1f)) { t = it; modifica.value = false }
            if (t == 0) {
                if (modifica.value) Pulsante("Fine", icona = Icons.Rounded.Check) { modifica.value = false }
                else {
                    Tasto(Icons.Rounded.Fullscreen, "Plancia a tutto schermo") { Stato.pagina.value = "plancia" }
                    // modificare la plancia si fa da fermi: solo un'icona, senza scritta (un menu a tendina farebbe ricomparire le barre di Android)
                    Tasto(Icons.Rounded.Edit, "Modifica la plancia") { modifica.value = true }
                }
            }
        }
        if (t == 0 && !modifica.value && !vivo.viaggio) Nota(if (legame != Legame.COLLEGATO) "I dati della Golf arrivano dal telefono, che adesso non è collegato." else if (vivo.v["dongle"] == 0.0) "Dongle muto: velocità e percorso dal GPS del telefono." else "I valori compaiono col dongle collegato e il quadro acceso.", Modifier.padding(horizontal = 20.dp), righe = 1)
        if (t == 0) Box(Modifier.weight(1f)) { PlanciaVista(a, vivo, modifica) }
        else Box(Modifier.weight(1f).padding(24.dp, 4.dp)) { when (t) { 1 -> Viaggi(info); 2 -> Rifornimenti(); else -> StatoAuto(info, vivo) } }
    }
}

private fun eur(x: Double) = "%.2f €".format(Locale.ITALY, x)

@Composable
private fun Viaggi(info: Info) {
    val l = info.viaggi
    var aperto by remember { mutableStateOf<Viaggio?>(null) }
    fun apri(v: Viaggio) { Stato.viaggio.value = null; Servizio.manda(org.json.JSONObject().put("t", "viaggio").put("inizio", v.inizio)); aperto = v }
    val chiesto by Stato.apriViaggio.collectAsStateWithLifecycle()
    LaunchedEffect(chiesto) { chiesto?.let { c -> l.firstOrNull { it.inizio == c }?.let(::apri); Stato.apriViaggio.value = null } }
    aperto?.let { v -> androidx.activity.compose.BackHandler { aperto = null }; return DettaglioViaggio(v) { aperto = null } }
    LazyColumn {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                info.settimana?.let { Riepilogo("Questa settimana", it, Modifier.weight(1f)) }
                info.mese?.let { Riepilogo("Questo mese", it, Modifier.weight(1f)) }
                if (info.settimana == null && info.mese == null) Spacer(Modifier.weight(1f))
                Pulsante("Nuovo viaggio", icona = Icons.Rounded.PlayArrow, principale = false) { Servizio.ordine("nuovoViaggio") }
            }
            if (l.isEmpty()) Nota("Nessun viaggio: compaiono qui quando il telefono è collegato.", Modifier.padding(vertical = 16.dp))
        }
        items(l) { v ->
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { apri(v) }
                .heightIn(min = Dito), verticalAlignment = Alignment.CenterVertically) {
                val giorno = SimpleDateFormat("EEEE d MMMM", Locale.ITALY); val ora = SimpleDateFormat("HH:mm", Locale.ITALY)
                Column(Modifier.weight(1.6f)) {
                    UnaRiga(giorno.format(Date(v.inizio)).replaceFirstChar { it.uppercase() }, peso = FontWeight.Medium)
                    UnaRiga("dalle ${ora.format(Date(v.inizio))} alle ${ora.format(Date(v.fine))}", T.PICCOLO, colore = C.tenue)
                }
                Text("%.1f km".format(Locale.ITALY, v.km), Modifier.weight(1f), style = Cifre, fontSize = T.TESTO.sp, fontWeight = FontWeight.Medium)
                Text(v.kmL?.let { "%.1f km/l".format(Locale.ITALY, it) } ?: "", Modifier.weight(1f), style = Cifre, fontSize = T.TESTO.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(32.dp), tint = C.tenue)
            }
            HorizontalDivider(color = C.alto)
        }
    }
}

/** Km e spesa di un periodo, con litri e consumo sotto. */
@Composable
private fun Riepilogo(titolo: String, s: Spesa, m: Modifier) = Column(m.clip(Angoli).background(C.alto).padding(16.dp, 8.dp)) {
    UnaRiga(titolo, T.PICCOLO, colore = C.tenue)
    UnaRiga("%.0f km, %s".format(Locale.ITALY, s.km, eur(s.euro)), peso = FontWeight.SemiBold)
    UnaRiga("%.1f litri".format(Locale.ITALY, s.litri) + if (s.litri > 0.1) ", %.1f km/l".format(Locale.ITALY, s.km / s.litri) else "", T.PICCOLO, colore = C.tenue)
}

/** Un viaggio aperto: a sinistra la mappa col percorso colorato per velocità, a destra i numeri. */
@Composable
private fun DettaglioViaggio(v: Viaggio, chiudi: () -> Unit) = Column(Modifier.fillMaxSize()) {
    val d by Stato.viaggio.collectAsStateWithLifecycle()
    val x = d?.takeIf { it.optLong("inizio") == v.inizio }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Tasto(Icons.AutoMirrored.Rounded.ArrowBack, "Torna ai viaggi", onClick = chiudi)
        Column(Modifier.padding(start = 8.dp)) {
            UnaRiga(SimpleDateFormat("EEEE d MMMM", Locale.ITALY).format(Date(v.inizio)).replaceFirstChar { it.uppercase() }, T.VALORE, peso = FontWeight.SemiBold)
            UnaRiga(SimpleDateFormat("HH:mm", Locale.ITALY).let { "dalle ${it.format(Date(v.inizio))} alle ${it.format(Date(v.fine))}" }, T.PICCOLO, colore = C.tenue)
        }
    }
    if (x == null) { Attendi(v.inizio, Modifier.fillMaxWidth().padding(top = 16.dp)) { Servizio.manda(org.json.JSONObject().put("t", "viaggio").put("inizio", v.inizio)) }; return@Column }
    if (!x.optBoolean("ok")) { Nota("Il telefono non ha più questo viaggio.", Modifier.padding(16.dp)); return@Column }
    fun num(k: String) = if (!x.has(k) || x.isNull(k)) null else x.optDouble(k).takeIf { it.isFinite() }
    fun f(v: Double?, dec: Int = 0, u: String = "") = v?.let { "%.${dec}f".format(Locale.ITALY, it) + u } ?: "–"
    val punti = remember(x) { Messaggi.punti(x) }
    val s = x.optJSONArray("soste_dove"); val soste = (0 until (s?.length() ?: 0) / 2).map { s!!.optDouble(it * 2) to s.optDouble(it * 2 + 1) }.filter { it.first.isFinite() && it.second.isFinite() }
    Row(Modifier.fillMaxSize().padding(top = 8.dp)) {
        Box(Modifier.weight(1.25f).fillMaxHeight().clip(Angoli)) {      // la mappa disegnerebbe anche fuori
            if (punti.size >= 2) MappaPercorso(punti, soste, Modifier.fillMaxSize()) else Nota("Percorso non registrato.", Modifier.align(Alignment.Center))
        }
        LazyColumn(Modifier.weight(1f).fillMaxHeight().padding(start = 22.dp)) { item {
            Row { Dato("Distanza", f(num("km"), 1), "km", Modifier.weight(1f), dim = T.TITOLO); Dato("Consumo", f(num("kml"), 1), "km/l", Modifier.weight(1f), dim = T.TITOLO) }
            x.optString("costo").ifEmpty { null }?.let { Text(it, Modifier.padding(vertical = 10.dp).clip(Angoli).background(C.blu).padding(16.dp, 8.dp), color = androidx.compose.ui.graphics.Color.White, fontSize = T.TESTO.sp, fontWeight = FontWeight.Bold) }
            num("benzina")?.let { RigaValore("Benzina", eur(it)) }; num("caselli")?.let { RigaValore("Caselli", eur(it)) }
            if (punti.size >= 2) Velocita(punti.map { it.third }, Modifier.fillMaxWidth().height(110.dp).padding(vertical = 6.dp))
            RigaValore("Durata", durata(num("durata")?.div(60)))
            RigaValore("Alla guida", durata(num("guida")?.div(60)))
            RigaValore("Soste", x.optInt("soste").let { if (it == 0) "nessuna" else "$it, ${durata(num("sosta")?.div(60))}" })
            RigaValore("Velocità media", f(num("velMedia"), 0, " km/h")); RigaValore("Velocità massima", f(num("velMax"), 0, " km/h"))
            RigaValore("Benzina usata", f(num("litri"), 1, " litri"))
            RigaValore("Serbatoio", "${f(num("carbInizio"), 0, " %")} → ${f(num("carbFine"), 0, " %")}")
            RigaValore("Giri massimi", f(num("giriMax")?.takeIf { it > 0 })); RigaValore("Motore al massimo", f(num("tempMax"), 0, " °C"))
            if (x.optString("tipo") == "gps") Nota("Senza dongle: km dal GPS, benzina stimata.")
            x.optJSONArray("allarmi")?.let { a -> (0 until a.length()).forEach { Text(a.optString(it), color = C.rosso) } }
        } }
    }
}

/** I rifornimenti registrati sul telefono; toccandone uno si vede la foto del display del distributore. */
@Composable
private fun Rifornimenti() {
    val l by Stato.rifornimenti.collectAsStateWithLifecycle()
    var aperto by remember { mutableStateOf<Pieno?>(null) }
    fun chiedi() { Servizio.manda(org.json.JSONObject().put("t", "rifornimenti")) }
    LaunchedEffect(Unit) { Stato.rifornimenti.value = null; chiedi() }
    aperto?.let { p -> androidx.activity.compose.BackHandler { aperto = null }; return Rifornimento(p) { aperto = null } }
    val x = l
    when {
        x == null -> Attendi(Unit) { chiedi() }
        x.isEmpty() -> Vuoto(Icons.Rounded.LocalGasStation, "Nessun rifornimento", "I rifornimenti si registrano sul telefono, in Auto OBD, con la foto del display del distributore.")
        else -> LazyColumn { items(x) { p ->
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { Stato.foto.value = null; aperto = p }.heightIn(min = Dito), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1.6f)) {
                    UnaRiga(SimpleDateFormat("EEEE d MMMM", Locale.ITALY).format(Date(p.quando)).replaceFirstChar { it.uppercase() } + if (p.pieno) ", pieno" else "", peso = FontWeight.Medium)
                    UnaRiga(p.distributore.ifEmpty { "Distributore non riconosciuto" }, T.PICCOLO, colore = C.tenue)
                }
                Text(p.litri?.let { "%.1f l".format(Locale.ITALY, it) } ?: "", Modifier.weight(0.8f), style = Cifre, fontSize = T.TESTO.sp, fontWeight = FontWeight.Medium)
                Text(p.euro?.let(::eur) ?: "", Modifier.weight(0.9f), style = Cifre, fontSize = T.TESTO.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(32.dp), tint = C.tenue)
            }
            HorizontalDivider(color = C.alto)
        } }
    }
}

@Composable
private fun Rifornimento(p: Pieno, chiudi: () -> Unit) = Column(Modifier.fillMaxSize()) {
    fun foto() = Servizio.manda(org.json.JSONObject().put("t", "foto").put("quando", p.quando))
    if (p.foto) LaunchedEffect(p.quando) { foto() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Tasto(Icons.AutoMirrored.Rounded.ArrowBack, "Torna ai rifornimenti", onClick = chiudi)
        Column(Modifier.padding(start = 8.dp)) {
            UnaRiga(SimpleDateFormat("EEEE d MMMM, HH:mm", Locale.ITALY).format(Date(p.quando)).replaceFirstChar { it.uppercase() }, T.VALORE, peso = FontWeight.SemiBold)
            UnaRiga(p.distributore.ifEmpty { "Distributore non riconosciuto" }, T.PICCOLO, colore = C.tenue)
        }
    }
    Row(Modifier.fillMaxSize().padding(top = 8.dp)) {
        Box(Modifier.weight(1.25f).fillMaxHeight().clip(Angoli).background(C.alto), Alignment.Center) {
            val f by Stato.foto.collectAsStateWithLifecycle()
            val x = f?.takeIf { it.first == p.quando }
            when {
                !p.foto -> Nota("Senza foto del display.")
                x == null -> Attendi(p.quando, Modifier.width(260.dp)) { foto() }
                x.second == null -> Nota("La foto non è più sul telefono.")
                else -> Image(remember(x) { x.second!!.asImageBitmap() }, "Foto del display del distributore", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxHeight().padding(start = 22.dp)) { item {
            RigaValore("Litri", p.litri?.let { "%.2f".format(Locale.ITALY, it) } ?: "–")
            RigaValore("Spesa", p.euro?.let(::eur) ?: "–")
            RigaValore("Prezzo", p.prezzo?.let { "%.3f €/l".format(Locale.ITALY, it) } ?: "–")
            RigaValore("Chilometri", p.km?.let { "%,.0f km".format(Locale.ITALY, it) } ?: "–")
            RigaValore("Pieno", if (p.pieno) "sì" else "no")
        } }
    }
}

/** "20/11/2026, tra 12 giorni"; per il tagliando a km "tra 1.200 km". */
fun scadenza(s: Scadenza): String {
    val data = s.data.split('-').takeIf { it.size == 3 }?.reversed()?.joinToString("/") ?: s.data
    val g = s.giorni
    return when {
        s.km != null -> if (s.km <= 0) "da fare: passati %,.0f km".format(Locale.ITALY, -s.km) else "tra %,.0f km".format(Locale.ITALY, s.km)
        g == null -> data
        else -> "$data, " + when { g < -1 -> "scaduta da ${-g} giorni"; g == -1 -> "scaduta ieri"; g == 0 -> "oggi"; g == 1 -> "domani"; else -> "tra $g giorni" }
    }
}

@Composable
private fun StatoAuto(i: Info, x: Vivo) = if (i.app.isEmpty()) Vuoto(Icons.Rounded.CarRepair, "Stato non disponibile", "Lo stato della Golf compare qui quando il telefono è collegato.") else LazyColumn {
    item {
        i.km?.let { RigaValore("Chilometri", "%,.0f km".format(Locale.ITALY, it)) }
        if (i.scadenze.isNotEmpty()) i.scadenze.forEach { s ->
            val vicina = (s.giorni ?: 999) <= 30 || (s.km ?: 9999.0) <= 1000
            RigaValore(s.nome, scadenza(s), if ((s.giorni ?: 0) < 0 || (s.km ?: 1.0) <= 0) C.rosso else if (vicina) C.ambra else C.testo)
        }
        else if (i.scadenza.isNotEmpty()) RigaValore("Prossima scadenza", i.scadenza)
        x.batteria?.let { RigaValore("Batteria del telefono", "$it %", if (it < 20) C.ambra else C.testo) }
        Row(Modifier.padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (i.guasti.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null, Modifier.size(36.dp), tint = if (i.guasti.isEmpty()) C.verde else C.rosso)
            Titolo(if (i.guasti.isEmpty()) "Nessun errore nelle centraline" else "Errori nelle centraline", Modifier.padding(start = 12.dp).weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Nota(if (i.letti > 0) "Letti dal telefono ${quando(i.letti)}." else "All'ultima lettura fatta dal telefono.", Modifier.weight(1f).padding(end = 12.dp))
            Pulsante("Leggi adesso", icona = Icons.Rounded.Refresh, principale = false) { Servizio.ordine("leggiGuasti") }
        }
    }
    items(i.guasti) { g ->
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Text("${g.codice}  ${g.testo}", color = if (g.presente) C.rosso else C.testo)
            Nota("${g.dove}, ${if (g.presente) "presente adesso" else "in memoria"}")
            if (g.effetto.isNotEmpty()) Nota("Cosa comporta: ${g.effetto}", colore = C.testo)
            if (g.cosa.isNotEmpty()) Nota("Cosa fare: ${g.cosa}", colore = C.testo)
        }
    }
}

/** Pagina vuota: un'icona, cosa manca e cosa fare, al centro. */
@Composable
fun Vuoto(icona: androidx.compose.ui.graphics.vector.ImageVector, titolo: String, nota: String) = Box(Modifier.fillMaxSize(), Alignment.Center) {
    Column(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Icon(icona, null, Modifier.size(72.dp), tint = C.tenue); Titolo(titolo); Nota(nota, righe = 3)
    }
}
