package org.prandoni.autoradio.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import org.prandoni.autoobd.Griglia
import org.prandoni.autoobd.Istante
import org.prandoni.autoobd.Pagina
import org.prandoni.autoobd.Sensori
import org.prandoni.autoobd.Strumento
import org.prandoni.autoobd.Tipo
import org.prandoni.autoobd.ui.PlanciaScheda
import org.prandoni.autoradio.*
import org.prandoni.autoobd.ui.C as Cauto
import org.prandoni.autoobd.ui.Tema as TemaAuto

/** La plancia della radio: 24 colonne e 12 righe riempiono la pagina senza scorrere. Salvata sulla radio, separata da quella del telefono. */
object PlanciaRadio {
    const val COLONNE = 24
    fun partenza() = listOf(
        Pagina("Guida", listOf(
            Strumento("velocita", Tipo.LANCETTA, 0, 0, 9, 9),
            Strumento("giri", Tipo.LANCETTA, 15, 0, 9, 9, rossoDa = 5500.0),
            Strumento("km_l", Tipo.NUMERICO, 9, 0, 6, 3),
            Strumento("km_l_medio", Tipo.NUMERICO, 9, 3, 6, 3),
            Strumento("temp_liquido", Tipo.NUMERICO, 9, 6, 6, 3),
            Strumento("carburante", Tipo.BARRA, 0, 9, 9, 3),
            Strumento("km_viaggio", Tipo.NUMERICO, 9, 9, 6, 3),
            Strumento("turbo", Tipo.BARRA, 15, 9, 9, 3, rossoDa = 1.2))),
        Pagina("Motore", listOf(
            Strumento("turbo", Tipo.LANCETTA, 0, 0, 8, 8, rossoDa = 1.2),
            Strumento("temp_liquido", Tipo.LANCETTA, 8, 0, 8, 8, rossoDa = 115.0),
            Strumento("carico", Tipo.LANCETTA, 16, 0, 8, 8),
            Strumento("giri", Tipo.GRAFICO, 0, 8, 16, 4),
            Strumento("tensione_ecu", Tipo.NUMERICO, 16, 8, 4, 4),
            Strumento("temp_esterna", Tipo.NUMERICO, 20, 8, 4, 4))))
}

/** Strumenti che si aggiungono, spostano e allargano col dito, con lo stesso editor di Auto OBD; anche in marcia. */
@Composable
fun PlanciaVista(a: MainActivity, vivo: Vivo, modifica: MutableState<Boolean>) {
    val scuro = C.scuro
    remember(scuro) { Griglia.COLONNE = PlanciaRadio.COLONNE; Griglia.adattaAltezza = true; Cauto.chiaro = !scuro; org.prandoni.autoobd.ui.Stili.perRadio = true; org.prandoni.autoobd.ui.carattereApp = Inter; scuro }
    val istante = remember(vivo) { Istante(vivo.v, vivo.allarmiId, System.currentTimeMillis(), vivo.viaggio) }      // strumenti in allarme in rosso, come sul telefono
    TemaAuto { PlanciaScheda(a.filesDir, Sensori.tutti, istante, a.pref.paginaPlancia, { a.pref.paginaPlancia = it }, modificato = modifica, testata = false, soloDaFermo = false, partenza = PlanciaRadio::partenza) }
}

/** La plancia da sola, a tutto schermo. */
@Composable
fun PlanciaIntera(a: MainActivity, vivo: Vivo) = Piano(Modifier.fillMaxSize()) {
    PlanciaVista(a, vivo, remember { mutableStateOf(false) })
    Tasto(Icons.Rounded.FullscreenExit, "Riduci", Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(C.alto.copy(alpha = 0.7f))) { Stato.pagina.value = "golf" }
}
