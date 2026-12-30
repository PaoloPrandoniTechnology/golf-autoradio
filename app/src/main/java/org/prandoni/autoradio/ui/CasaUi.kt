package org.prandoni.autoradio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.prandoni.autoradio.*

const val PLANCIA = "/auto-radio/casa"

/** Le pagine della plancia dell'auto, nella barra dell'app. */
private val Viste = listOf("In auto" to "/auto-radio/casa", "TG" to "/auto-radio/tg", "Documentari" to "/auto-radio/documentari")

/** La plancia di Home Assistant per l'auto: si entra una volta sola; il cancello è nella fila in fondo. */
@Composable
fun CasaPagina(a: MainActivity, legame: Legame) = if (a.pref.casa.isEmpty()) Column(Modifier.fillMaxSize().clip(Scheda).background(C.piano), Arrangement.Center, Alignment.CenterHorizontally) {
    Nota("Per vedere qui Home Assistant scrivi il suo indirizzo in Impostazioni, Casa.") } else Pagine(a, "casa", a.pref.casa + PLANCIA) { w ->
    var vista by remember { mutableStateOf(0) }
    Scelte(Viste.map { it.first }, vista, Modifier.weight(1f)) { vista = it; w.dentro(a.pref.casa + Viste[it].second) }
    Tasto(Icons.Rounded.Dashboard, "Tutte le plance di casa") { vista = -1; w.dentro(a.pref.casa + "/") }
}

/** Barra di comandi sopra una pagina web. */
@Composable
private fun Pagine(a: MainActivity, nome: String, url: String, via: (Web) -> Unit = { it.ferma() }, comandi: @Composable RowScope.(Web) -> Unit) {
    val w = remember(nome) { a.web(nome) }
    // cambiando pagina (anche col tasto Home) il TG e i documentari non devono continuare a parlare sopra Maps
    DisposableEffect(w) { w.torna(); onDispose { via(w) } }
    val guaio by w.errore.collectAsStateWithLifecycle()
    LaunchedEffect(w) { w.vai(url) }       // si parte sempre da qui: le altre plance si aprono coi pulsanti
    BackHandler { if (!w.indietro()) Stato.pagina.value = "home" }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().clip(Scheda).background(C.piano).padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Tasto(Icons.AutoMirrored.Rounded.ArrowBack, "Indietro") { if (!w.indietro()) Stato.pagina.value = "home" }
            comandi(w)
            Tasto(Icons.Rounded.Refresh, "Ricarica") { w.reload() }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth().clip(Scheda)) {
            VistaFissa(w, Modifier.fillMaxSize())
            if (guaio.isNotEmpty()) Column(Modifier.fillMaxSize().background(C.piano), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Nota(guaio); Pulsante("Riprova") { w.loadUrl(url) } }
        }
    }
}

/** Una pagina video di casa (TG, documentari). */
@Composable
fun PaginaWeb(a: MainActivity, titolo: String, url: String, chiudi: () -> Unit) =
    Pagine(a, "video", url, { it.ferma(); it.loadUrl("about:blank") }) { w -> UnaRiga(titolo, T.VALORE, Modifier.weight(1f), peso = FontWeight.SemiBold); Pulsante("Tutte le app", principale = false) { w.loadUrl("about:blank"); chiudi() } }
