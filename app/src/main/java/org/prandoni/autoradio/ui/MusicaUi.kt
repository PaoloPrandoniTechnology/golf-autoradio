package org.prandoni.autoradio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.prandoni.autoradio.*
import kotlin.math.roundToInt

fun minuti(ms: Long) = (ms / 1000).let { if (it >= 3600) "%d:%02d:%02d".format(it / 3600, it / 60 % 60, it % 60) else "%d:%02d".format(it / 60, it % 60) }

/** A sinistra cosa suona, grande, con comandi e volume a tasti; a destra le app musicali in icone e gli elenchi di quella scelta. */
@Composable
fun MusicaPagina(a: MainActivity) = Row(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
    val b by Stato.brano.collectAsStateWithLifecycle()
    val foto by Stato.copertina.collectAsStateWithLifecycle()
    Piano(Modifier.weight(1.25f).fillMaxHeight()) {
        Column(Modifier.fillMaxSize().padding(28.dp, 24.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Copertina(foto, Modifier.size(220.dp).clip(Angoli))
                Column(Modifier.padding(start = 26.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    UnaRiga(b.app.ifEmpty { "Musica del telefono" }, T.PICCOLO, colore = C.tenue)
                    RigaAdatta(b.titolo.ifEmpty { "Nessun brano" }, T.TITOLO, 24, peso = FontWeight.SemiBold, righe = 3)
                    if (b.artista.isNotEmpty()) RigaAdatta(b.artista, T.TESTO, T.PICCOLO, colore = C.tenue)
                }
            }
            if (b.durata > 0) Avanzamento(b) else Nota(if (b.pkg.isEmpty()) "Premi play: riparte l'ultima app ascoltata in auto." else if (b.suona) "In diretta" else "In pausa")
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) { Comandi(b) }
            // il volume a tasti: in marcia un tocco è più sicuro che trascinare una barra
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tasto(Icons.AutoMirrored.Rounded.VolumeDown, "Volume più basso", attivo = b.vol > 0) { Servizio.musica("volume", "v" to (b.vol - 1).coerceAtLeast(0)) }
                var tiro by remember(b.vol) { mutableStateOf<Float?>(null) }
                Slider(tiro ?: b.vol.toFloat(), { tiro = it }, Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = "Volume del telefono" }, valueRange = 0f..b.volMax.toFloat(),
                    onValueChangeFinished = { tiro?.let { Servizio.musica("volume", "v" to it.roundToInt()) } }, colors = barra())
                Tasto(Icons.AutoMirrored.Rounded.VolumeUp, "Volume più alto", attivo = b.vol < b.volMax) { Servizio.musica("volume", "v" to (b.vol + 1).coerceAtMost(b.volMax)) }
            }
        }
    }
    Sfoglia(a, Modifier.weight(1f).fillMaxHeight(), b)
}

@Composable
private fun barra() = SliderDefaults.colors(thumbColor = C.luce, activeTrackColor = C.luce, inactiveTrackColor = C.alto, disabledThumbColor = C.luce, disabledActiveTrackColor = C.luce, disabledInactiveTrackColor = C.alto)

@Composable
private fun Avanzamento(b: Brano) {
    val ora = orologio(500)
    var tiro by remember(b) { mutableStateOf<Float?>(null) }
    val pos = tiro?.toLong() ?: b.posizione(maxOf(ora, b.da))
    Column {
        Slider(pos.toFloat(), { tiro = it }, Modifier.semantics { contentDescription = "Posizione nel brano" }, enabled = b.cerca, valueRange = 0f..b.durata.toFloat(),
            onValueChangeFinished = { tiro?.let { Servizio.musica("vai", "ms" to it.toLong()) } }, colors = barra())
        Row { Text(minuti(pos), style = Cifre, color = C.tenue, fontSize = T.PICCOLO.sp); Spacer(Modifier.weight(1f)); Text(minuti(b.durata), style = Cifre, color = C.tenue, fontSize = T.PICCOLO.sp) }
    }
}

@Composable
private fun Sfoglia(a: MainActivity, m: Modifier, b: Brano) {
    val app by Stato.app.collectAsStateWithLifecycle()
    val elenco by Stato.elenco.collectAsStateWithLifecycle()
    val suRadio by Stato.telefono.collectAsStateWithLifecycle()
    var quale by remember { mutableStateOf<AppTelefono?>(null) }
    var strada by remember { mutableStateOf(listOf<Pair<String, String>>()) }        // cartelle aperte: identificativo e titolo
    fun apri(x: AppTelefono, s: List<Pair<String, String>>) { quale = x; strada = s; Servizio.musica("sfoglia", "p" to x.pkg, "id" to s.last().first) }
    val icone by Stato.telefono.collectAsStateWithLifecycle()
    LaunchedEffect(b.pkg, app) { if (quale == null) app.firstOrNull { it.pkg == b.pkg }?.let { apri(it, listOf("" to it.nome)) } }       // si apre da sola l'app che suona
    Piano(m) { Column(Modifier.fillMaxSize()) {
        if (app.isEmpty()) { Titolo("Musica", Modifier.padding(24.dp, 20.dp, 24.dp, 10.dp)); Nota("Le app della musica compaiono qui quando il telefono è collegato.", Modifier.padding(horizontal = 24.dp)); return@Column }
        LazyRow(Modifier.fillMaxWidth().padding(top = 14.dp), contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(app, key = { it.pkg }) { x ->
            val qui = quale?.pkg == x.pkg
            val foto = icone.firstOrNull { it.pkg == x.pkg }?.icona ?: x.icona
            Column(Modifier.width(128.dp).clip(Angoli).background(if (qui) C.alto else Color.Transparent).selectable(qui, role = Role.Tab) { apri(x, listOf("" to x.nome)) }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp)) {
                    if (foto != null) Image(remember(foto) { foto.asImageBitmap() }, null, Modifier.fillMaxSize().clip(Angoli)) else Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(), tint = C.tenue)
                    if (x.pkg == b.pkg && b.suona) Box(Modifier.align(Alignment.TopEnd).size(16.dp).clip(Tondo).background(C.luce))
                }
                UnaRiga(x.nome, T.PICCOLO, Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp), if (qui) C.testo else C.tenue)
            }
        } }
        val q = quale ?: run { Nota("Tocca un'app per vedere stazioni e playlist.", Modifier.padding(24.dp)); return@Column }
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (strada.size > 1) Tasto(Icons.AutoMirrored.Rounded.ArrowBack, "Indietro") { apri(q, strada.dropLast(1)) }
            // il nome dell'app è già sotto la sua icona: il titolo serve solo dentro un elenco
            Box(Modifier.weight(1f).padding(horizontal = 14.dp)) { if (strada.size > 1) RigaAdatta(strada.last().second, T.VALORE, 20, peso = FontWeight.SemiBold) }
            if (suRadio.any { it.pkg == q.pkg }) { Tasto(Icons.AutoMirrored.Rounded.OpenInNew, "Apri ${q.nome}") { Apri.telefono(a, q.pkg) }; Spacer(Modifier.width(8.dp)) }
            Pulsante("Riproduci", icona = Icons.Rounded.PlayArrow) { Servizio.musica("app", "p" to q.pkg) }
        }
        val e = elenco?.takeIf { it.pkg == q.pkg && it.id == strada.last().first }
        val voci = e?.voci
        when {
            e == null -> Attendi(q.pkg to strada.last().first) { apri(q, strada) }
            voci == null -> Nota("${q.nome} non mostra i suoi elenchi alle altre app. Riproduci la fa ripartire da dov'era rimasta; per cambiare stazione o playlist aprila col tasto qui sopra.", Modifier.padding(24.dp), righe = 6)
            voci.isEmpty() -> Nota("Questo elenco è vuoto.", Modifier.padding(24.dp))
            else -> LazyColumn { items(voci) { v -> Riga(v.titolo, v.sotto, false, !v.suona) { if (!v.suona) apri(q, strada + (v.id to v.titolo)) else Servizio.musica("suona", "p" to q.pkg, "id" to v.id) } } }
        }
    } }
}

@Composable
private fun Riga(t: String, sotto: String, accesa: Boolean, apre: Boolean = true, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().background(if (accesa) C.alto else C.piano).clickable(role = Role.Button, onClick = onClick).heightIn(min = Dito).padding(24.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { UnaRiga(t); if (sotto.isNotEmpty()) UnaRiga(sotto, T.PICCOLO, colore = C.tenue) }
        Icon(if (apre) Icons.Rounded.ChevronRight else Icons.Rounded.PlayArrow, null, Modifier.size(32.dp), tint = if (apre) C.tenue else C.luce)
    }
