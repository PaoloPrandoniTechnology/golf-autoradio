package org.prandoni.autoradio.ui

import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.prandoni.autoradio.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class Pagina(val id: String, val nome: String, val icona: ImageVector)
private val Pagine = listOf(Pagina("home", "Home", Icons.Rounded.Home), Pagina("musica", "Musica", Icons.Rounded.MusicNote),
    Pagina("golf", "Auto", Icons.Rounded.Speed), Pagina("casa", "Casa", Icons.Rounded.Cottage),
    Pagina("app", "App", Icons.Rounded.Apps))

/** Mette in pagina una vista che vive nella schermata, spostandola da dov'era. */
@Composable
fun VistaFissa(v: View, m: Modifier = Modifier) = AndroidView({ (v.parent as? ViewGroup)?.removeView(v); v }, m)

/** I dati dal vivo letti qui dentro: ogni secondo si rifà solo la pagina, non tutto lo schermo. */
@Composable
private fun Adesso(v: State<Vivo>, pagina: @Composable (Vivo) -> Unit) = pagina(v.value)

/** Si aggiorna ogni [ogni] ms. */
@Composable
fun orologio(ogni: Long): Long { val t by produceState(adesso(), ogni) { while (true) { value = adesso(); delay(ogni) } }; return t }

@Composable
fun Schermo(a: MainActivity) {
    var tema by remember { mutableStateOf(a.pref.tema) }
    val giorno by Stato.giorno.collectAsStateWithLifecycle()
    val scuro = if (tema == 0) !giorno else tema == 1
    var intero by remember { mutableStateOf(false) }           // app del telefono senza le pagine a sinistra
    Tema(scuro) {
        val pagina by Stato.pagina.collectAsStateWithLifecycle()
        val legame by Stato.legame.collectAsStateWithLifecycle()
        val vivoOra = Stato.vivo.collectAsStateWithLifecycle()
        val esito by Stato.esito.collectAsStateWithLifecycle()
        var pronta by remember { mutableStateOf(a.pref.pronta) }
        LaunchedEffect(esito) { if (esito != null) { delay(6000); Stato.esito.value = null } }
        val luce by remember { derivedStateOf { val vivo = vivoOra.value; when {          // i dati cambiano ogni secondo: qui si ridisegna solo se cambia la luce
            vivo.allarmi.isNotEmpty() -> Luce.Allarme
            legame != Legame.COLLEGATO && legame != Legame.DA_ABBINARE -> Luce.Cerca
            else -> vivo.svolta?.takeIf { it.metri != null && it.metri <= 500 && it.dir.endsWith("STRA") }
                ?.let { Luce.Gira(it.dir.endsWith("DESTRA"), 1 - it.metri!! / 500f) } ?: Luce.Ferma
        } } }
        LaunchedEffect(pagina) { if (pagina != "telefono") intero = false }
        BackHandler { if (pagina != "home") Stato.pagina.value = "home" }       // sulla Home non fa niente: è la schermata di partenza
        Box(Modifier.fillMaxSize().background(C.fondo).then(if (a.pref.pieno) Modifier else Modifier.systemBarsPadding()).imePadding()) {
            Column {
                LineaDiLuce(luce)
                if (!pronta) Preparazione(a) { a.pref.pronta = true; pronta = true; Stato.pagina.value = "home" }
                else Row(Modifier.fillMaxSize()) {
                    val pieno = pagina == "plancia" || (pagina == "telefono" && intero)
                    if (!pieno) Binario(pagina, legame, vivoOra) { tema = if (scuro) 2 else 1; a.pref.tema = tema }
                    // le pagine sono schede staccate dal bordo; in fondo la stessa fila (musica e cancello) quasi ovunque
                    Column(Modifier.weight(1f).fillMaxHeight().then(if (pieno || pagina == "telefono") Modifier else Modifier.padding(8.dp)), Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { Adesso(vivoOra) { vivo ->
                        when (pagina) {
                            "musica" -> MusicaPagina(a)
                            "telefono" -> TelefonoPagina(legame, intero) { intero = it }
                            "golf" -> GolfPagina(a, vivo, legame)
                            "plancia" -> PlanciaIntera(a, vivo)
                            "casa" -> CasaPagina(a, legame)
                            "app" -> AppPagina(a)
                            "imposta" -> Imposta(a, { tema = it }) { pronta = false }
                            else -> HomePagina(a, vivo, legame) { intero = true; Stato.pagina.value = "telefono" }
                        } }
                    }
                    if (pagina in setOf("golf", "casa", "app", "imposta")) Fila(legame == Legame.COLLEGATO)
                    }
                }
            }
            if (pronta && legame == Legame.COLLEGATO) AppAperte(a, Modifier.align(Alignment.BottomCenter))
            val prepara by Stato.prepara.collectAsStateWithLifecycle()
            if (prepara) Column(Modifier.fillMaxSize().background(C.fondo).clickable(remember { MutableInteractionSource() }, null) {}, Arrangement.Center, Alignment.CenterHorizontally) {
                CircularProgressIndicator(Modifier.size(56.dp), C.luce)
                Titolo("Preparo l'app per questa radio", Modifier.padding(top = 28.dp, bottom = 8.dp))
                Nota("Solo la prima volta, può volerci un minuto. Poi riparte da sola.")
            }
            // la versione nuova della Golf la dice un pallino su Impostazioni; le risposte ai comandi stanno in basso, sopra la fila dei tasti: in alto coprirebbero la svolta di Maps
            esito?.let { (t, ok) ->
                val su = if (C.scuro) Color(0xFF040A14) else Color.White
                Row(Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = Dito + 24.dp).clip(Angoli).background(if (ok) C.verde else C.rosso).padding(horizontal = 26.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (ok) Icons.Rounded.Check else Icons.Rounded.ErrorOutline, null, Modifier.size(28.dp), tint = su)
                    Text(t, Modifier.padding(start = 14.dp), color = su, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/** A sinistra, vicino a chi guida (staccato di 8 dp dal bordo, che sulla radio vera è coperto dalla cornice): in cima ora, temperatura e spesa del viaggio, sempre nello stesso posto; poi le pagine; in fondo impostazioni e chiaro/scuro. */
@Composable
private fun Binario(pagina: String, legame: Legame, vivo: State<Vivo>, cambiaTema: () -> Unit) = Column(Modifier.width(98.dp).fillMaxHeight().background(C.piano).padding(start = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val ora by produceState(Date()) { while (true) { value = Date(); delay(2000) } }
    val fuori by remember { derivedStateOf { vivo.value.v["temp_esterna"] } }
    val spesa by remember { derivedStateOf { vivo.value.v["costo_viaggio"]?.let { "%.2f €".format(Locale.ITALY, it) } } }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
        Text(SimpleDateFormat("HH:mm", Locale.ITALY).format(ora), style = Cifre, fontSize = 31.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        fuori?.let { Text("%.0f °C".format(Locale.ITALY, it), style = Cifre, color = if (it <= 3) C.luce else C.tenue, fontSize = T.PICCOLO.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium) }
        StatoTelefono(legame == Legame.COLLEGATO, vivo)
        spesa?.let { Text(it, Modifier.padding(top = 4.dp).clip(Angoli).background(C.blu).padding(horizontal = 8.dp, vertical = 2.dp).semantics(true) { contentDescription = "Spesa del viaggio $it" },
            style = Cifre, color = Color.White, fontSize = T.PICCOLO.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
    }
    val mostrata by Proiezione.app.collectAsStateWithLifecycle()
    val naviga = mostrata == Preferenze.MAPS || mostrata == Preferenze.WAZE
    for (p in Pagine) Voce(p.icona, p.nome, p.id == when { pagina != "telefono" -> pagina; naviga -> "home"; else -> "app" }, Modifier.weight(1f)) { Stato.pagina.value = p.id }
    // usate da fermi, in fondo; alte un dito, ma strette: il binario è largo quanto basta alle pagine
    val info by Stato.info.collectAsStateWithLifecycle()
    val nuova = info.apk > BuildConfig.VERSION_CODE
    Row(Modifier.fillMaxWidth().height(Dito)) {
        Box(Modifier.weight(1f).fillMaxHeight().background(if (pagina == "imposta") C.alto else Color.Transparent).selectable(pagina == "imposta", role = Role.Tab) { Stato.pagina.value = "imposta" }
            .semantics { contentDescription = if (legame == Legame.COLLEGATO && nuova) "Impostazioni, c'è una versione nuova della Golf" else "Impostazioni" }, Alignment.Center) {
            Icon(Icons.Rounded.Settings, null, Modifier.size(30.dp), tint = if (pagina == "imposta") C.luce else C.tenue)
            if (legame != Legame.COLLEGATO) Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(10.dp).clip(Tondo).background(C.ambra))
            else if (nuova) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(14.dp).clip(Tondo).background(C.luce))
        }
        Box(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = cambiaTema), Alignment.Center) {
            Icon(if (C.scuro) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, if (C.scuro) "Passa al tema chiaro" else "Passa al tema scuro", Modifier.size(30.dp), tint = C.tenue)
        }
    }
}

/** Sotto l'ora, piccolo: telefono collegato, tacche della rete, batteria e carica. Scollegato, solo il telefono barrato. */
@Composable
private fun StatoTelefono(collegato: Boolean, vivo: State<Vivo>) {
    val t by remember { derivedStateOf { vivo.value.let { Triple(it.batteria, it.carica, it.segnale) } } }
    val (batt, carica, segnale) = t
    val descrizione = if (!collegato) "Telefono non collegato" else listOfNotNull("Telefono collegato",
        segnale?.let { if (it < 0) "senza rete" else "rete $it tacche su 4" }, batt?.let { "batteria $it %" + if (carica == true) ", in carica" else "" }).joinToString(", ")
    Row(Modifier.padding(top = 2.dp).semantics(true) { contentDescription = descrizione }, Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
        if (!collegato) { Icon(Icons.Rounded.PhonelinkOff, null, Modifier.size(22.dp), tint = C.ambra); return@Row }
        // collegato lo dicono tacche e batteria: senza l'icona del telefono la cifra ci sta a 20
        segnale?.let { Icon(when (it) { -1 -> Icons.Rounded.SignalCellularOff; 0, 1 -> Icons.Rounded.SignalCellularAlt1Bar
            2 -> Icons.Rounded.SignalCellularAlt2Bar; else -> Icons.Rounded.SignalCellularAlt }, null, Modifier.size(18.dp), tint = if (it <= 0) C.ambra else C.tenue) }
        batt?.let {
            val basso = it < 20 && carica != true
            Icon(if (carica == true) Icons.Rounded.BatteryChargingFull else when { it >= 95 -> Icons.Rounded.BatteryFull; it >= 80 -> Icons.Rounded.Battery6Bar
                it >= 65 -> Icons.Rounded.Battery5Bar; it >= 50 -> Icons.Rounded.Battery4Bar; it >= 35 -> Icons.Rounded.Battery3Bar; it >= 20 -> Icons.Rounded.Battery2Bar
                it >= 8 -> Icons.Rounded.Battery1Bar; else -> Icons.Rounded.Battery0Bar }, null, Modifier.size(18.dp), tint = when { carica == true -> C.verde; basso -> C.ambra; else -> C.tenue })
            Text("$it", style = Cifre, color = if (basso) C.ambra else C.tenue, fontSize = T.PICCOLO.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun Voce(icona: ImageVector, nome: String, qui: Boolean, m: Modifier, onClick: () -> Unit) =
    Box(m.fillMaxWidth().background(if (qui) C.alto else Color.Transparent).selectable(qui, role = Role.Tab, onClick = onClick)) {
        if (qui) Box(Modifier.align(Alignment.CenterStart).width(5.dp).fillMaxHeight(0.6f).clip(Tondo).background(C.luce))
        Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            Icon(icona, null, Modifier.size(34.dp), tint = if (qui) C.luce else C.testo)
            UnaRiga(nome, T.PICCOLO, colore = if (qui) C.testo else C.tenue, peso = if (qui) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
