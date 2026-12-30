package org.prandoni.autoradio.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.prandoni.autoradio.*

/** Un'app del telefono, mostrata e comandata da qui. [intero]: senza le pagine a sinistra. */
@Composable
fun TelefonoPagina(legame: Legame, intero: Boolean, cambiaIntero: (Boolean) -> Unit) = Box(Modifier.fillMaxSize().background(Color.Black)) {
    // a tutto schermo il tasto Indietro della radio esce dal tutto schermo: arrivando all'app, Waze chiederebbe di chiudersi
    BackHandler { if (intero) cambiaIntero(false) else Proiezione.tasto(KeyEvent.KEYCODE_BACK) }
    Telefono(legame, Modifier.fillMaxSize().padding(start = if (intero) 0.dp else Dito))
    if (intero) Box(Modifier.align(Alignment.CenterStart).padding(8.dp).clip(RoundedCornerShape(38.dp)).background(Color(0x99040A14))) {
        Bottone(Icons.Rounded.Home, "Home", Color.White) { cambiaIntero(false); Stato.pagina.value = "home" }       // sopra l'app solo questo
    } else Column(Modifier.fillMaxHeight().background(C.piano), Arrangement.spacedBy(28.dp, Alignment.CenterVertically)) {
        // staccati: sbagliando tasto Indietro andrebbe all'app (a Maps)
        Bottone(Icons.AutoMirrored.Rounded.ArrowBack, "Indietro", C.testo) { Proiezione.tasto(KeyEvent.KEYCODE_BACK) }
        Bottone(Icons.Rounded.Fullscreen, "Tutto schermo", C.testo) { cambiaIntero(true) }
        Bottone(Icons.Rounded.Layers, "App aperte", C.testo) { Stato.pannelloAperte.value = true }
    }
}

/** L'app del telefono dal vivo, o perché non si vede. */
@Composable
fun Telefono(legame: Legame, m: Modifier) = Box(m) {
    val guaio by Proiezione.guaio.collectAsStateWithLifecycle()
    val accesa by Proiezione.accesa.collectAsStateWithLifecycle()
    val quale by Proiezione.app.collectAsStateWithLifecycle()
    val elenco by Stato.telefono.collectAsStateWithLifecycle()
    if (legame == Legame.COLLEGATO && !accesa && guaio.isEmpty()) LaunchedEffect(quale) {
        delay(15_000); Servizio.diario("app del telefono: nessuna immagine da 15 s"); Proiezione.guaio.value = "Il telefono non manda l'immagine: potrebbe essere bloccato da un suo messaggio"
    }
    AndroidView({ Proiezione.Vista(it) }, Modifier.fillMaxSize())
    if (legame != Legame.COLLEGATO || guaio.isNotEmpty() || !accesa) Column(Modifier.fillMaxSize().background(C.piano).padding(32.dp), Arrangement.spacedBy(18.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        val nome = elenco.firstOrNull { it.pkg == quale }?.nome ?: "App del telefono"
        Titolo(if (legame != Legame.COLLEGATO) "Aspetto il telefono" else nome)
        if (legame != Legame.COLLEGATO) Nota("$nome si apre appena il telefono si collega.") else if (guaio.isNotEmpty()) { Nota("$guaio."); Pulsante("Riprova") { Proiezione.chiedi() } }
        else LinearProgressIndicator(Modifier.width(260.dp), color = C.luce, trackColor = C.alto)
    }
}

@Composable
private fun Bottone(i: ImageVector, nome: String, tinta: Color, onClick: () -> Unit) =
    Box(Modifier.size(Dito).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(i, nome, Modifier.size(36.dp), tint = tinta) }

/** Il pannello delle app aperte sulla radio, da mostrare o chiudere. Si apre col tasto "App aperte" (pagina App e app del telefono). */
@Composable
fun AppAperte(a: MainActivity, m: Modifier) {
    val aperto by Stato.pannelloAperte.collectAsStateWithLifecycle()
    if (!aperto) return
    var su by remember { mutableStateOf(true) }
    LaunchedEffect(su) { if (!su) Stato.pannelloAperte.value = false }
    val l by Stato.aperte.collectAsStateWithLifecycle()
    val note by Stato.telefono.collectAsStateWithLifecycle()
    fun chiedi(id: Int = 0) = Servizio.manda(JSONObject().put("t", "aperte").put("chiudi", id))
    LaunchedEffect(Unit) { Stato.aperte.value = null; chiedi() }
    BackHandler { su = false }
    Box(Modifier.fillMaxSize().background(Color(0x99040A14)).clickable(remember { MutableInteractionSource() }, null) { su = false })
    Column(m.fillMaxWidth().background(C.piano).pointerInput(Unit) { var y = 0f; detectVerticalDragGestures({ y = 0f }) { _, d -> y += d; if (y > 60) su = false } }
        .clickable(remember { MutableInteractionSource() }, null) {}.padding(24.dp, 16.dp, 24.dp, 22.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            Titolo("App aperte", Modifier.weight(1f))
            if (!l.isNullOrEmpty()) { Pulsante("Chiudi tutte", principale = false) { chiedi(-1) }; Spacer(Modifier.width(10.dp)) }
            Tasto(Icons.Rounded.KeyboardArrowDown, "Nascondi") { su = false }
        }
        val x = l
        Box(Modifier.fillMaxWidth().height(170.dp).padding(top = 10.dp), Alignment.CenterStart) {
            if (x == null) Attendi(Unit, Modifier.width(260.dp)) { chiedi() }
            else if (x.isEmpty()) Nota("Nessuna app del telefono è aperta sulla radio.")
            else LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(x, key = { it.id }) { p ->
                val foto = note.firstOrNull { it.pkg == p.pkg }?.icona
                Box(Modifier.size(190.dp, 160.dp).clip(Angoli).background(C.alto).clickable(role = Role.Button) { su = false; Apri.telefono(a, p.pkg) }) {
                    Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, top = 24.dp)) {
                        if (foto != null) Image(remember(foto) { foto.asImageBitmap() }, null, Modifier.size(64.dp)) else Icon(Icons.Rounded.Android, null, Modifier.size(64.dp), tint = C.tenue)
                        UnaRiga(p.nome, T.PICCOLO, Modifier.padding(top = 10.dp, end = 10.dp))
                    }
                    Tasto(Icons.Rounded.Close, "Chiudi ${p.nome}", Modifier.align(Alignment.TopEnd)) { chiedi(p.id) }
                }
            } }
        }
    }
}

/** Le app del telefono scelte in Auto OBD, e le pagine video di casa. */
@Composable
fun AppPagina(a: MainActivity) {
    val l by Stato.telefono.collectAsStateWithLifecycle()
    var pagina by remember { mutableStateOf<Pair<String, String>?>(null) }
    pagina?.let { (t, u) -> return PaginaWeb(a, t, u) { pagina = null } }
    fun casa(t: String, u: String) { Servizio.musica("pausa"); pagina = t to a.pref.casa + u }
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize().background(C.piano), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (l.isNotEmpty()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            Row { Pulsante("App aperte", icona = Icons.Rounded.Layers, principale = false) { Stato.pannelloAperte.value = true } }
        }
        items(l, key = { it.pkg }) { x ->
            val foto = remember(x) { x.icona?.asImageBitmap() }
            Casella(x.nome, { Apri.telefono(a, x.pkg) }) { if (foto != null) Image(foto, null, Modifier.size(80.dp)) else Icon(Icons.Rounded.Android, null, Modifier.size(80.dp), tint = C.tenue) }
        }
        if (a.pref.casa.isNotEmpty()) item { Casella("TG di Casa", { casa("TG di Casa", "/auto-radio/tg") }) { Icon(Icons.Rounded.Newspaper, null, Modifier.size(80.dp).padding(8.dp), tint = C.luce) } }
        if (a.pref.casa.isNotEmpty()) item { Casella("Documentari", { casa("Documentari", "/auto-radio/documentari") }) { Icon(Icons.Rounded.Movie, null, Modifier.size(80.dp).padding(8.dp), tint = C.luce) } }
        if (l.isEmpty()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            Nota("Le app del telefono compaiono qui quando è collegato.", Modifier.padding(10.dp))
        }
    }
}

@Composable
private fun Casella(nome: String, onClick: () -> Unit, icona: @Composable () -> Unit) =
    Column(Modifier.clip(Angoli).clickable(role = Role.Button, onClick = onClick).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        icona(); Text(nome, Modifier.padding(top = 8.dp), fontSize = T.PICCOLO.sp, lineHeight = 24.sp, maxLines = 2, minLines = 2, textAlign = TextAlign.Center)
    }
