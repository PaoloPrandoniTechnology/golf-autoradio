package org.prandoni.autoradio.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import org.prandoni.autoradio.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** Colori del cruscotto: blu notte e luce azzurra; di giorno blu su grigio chiaro, leggibile col sole sullo schermo. */
class Colori(val fondo: Color, val piano: Color, val alto: Color, val testo: Color, val tenue: Color, val blu: Color, val luce: Color, val ambra: Color, val rosso: Color, val verde: Color, val scuro: Boolean)

val Notte = Colori(Color(0xFF040A14), Color(0xFF0B1626), Color(0xFF16263D), Color(0xFFEEF3FA), Color(0xFF9BACC4), Color(0xFF0F5CB8), Color(0xFF00B0F0), Color(0xFFFFB01F), Color(0xFFFF5A4F), Color(0xFF41CC90), true)
val Giorno = Colori(Color(0xFFC9D2DE), Color(0xFFF3F6FA), Color(0xFFDFE7F1), Color(0xFF001E50), Color(0xFF465876), Color(0xFF00437A), Color(0xFF0072BC), Color(0xFF9A5B00), Color(0xFFC3261C), Color(0xFF0B7548), false)
val LocalColori = staticCompositionLocalOf { Notte }
val C: Colori @Composable get() = LocalColori.current

/** Un solo carattere in tutta l'app: Inter (licenza OFL, LICENZA-INTER.txt), un file solo con tutti i pesi. */
@OptIn(ExperimentalTextApi::class)
private fun inter(peso: Int) = Font(R.font.inter, FontWeight(peso), variationSettings = FontVariation.Settings(FontVariation.weight(peso)))
val Inter = FontFamily(inter(400), inter(500), inter(600), inter(700))

/** Le sole cinque grandezze dell'app, in punti (1 punto ≈ 0,2 mm sulla radio): sotto [PICCOLO] non si scrive niente. */
object T { const val NUMERO = 64; const val TITOLO = 34; const val VALORE = 28; const val TESTO = 24; const val PICCOLO = 20 }

/** Cifre che non ballano quando cambiano. */
val Cifre = TextStyle(fontFamily = Inter, fontFeatureSettings = "tnum")

/** I tre angoli dell'app: tasti, schede, tondo. */
val Angoli = RoundedCornerShape(12.dp)
val Scheda = RoundedCornerShape(20.dp)
val Tondo = RoundedCornerShape(50)

/** Il lato minimo di tutto quello che si tocca: circa 15 mm, si prende senza guardare. */
val Dito = 76.dp

/**
 * Tutte le misure sono in seicentesimi del lato corto: sulla radio da 1024×600 un'unità è un pixel, e le altre radio vedono la stessa pagina
 * anche se dichiarano una densità a caso (capita spesso).
 */
@Composable
fun Tema(scuro: Boolean, contenuto: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val c = if (scuro) Notte else Giorno
    CompositionLocalProvider(LocalDensity provides Density(minOf(constraints.maxWidth, constraints.maxHeight) / 600f, 1f), LocalColori provides c) {
        val s = if (scuro) darkColorScheme(primary = c.luce, background = c.fondo, surface = c.piano, onSurface = c.testo, surfaceContainerHigh = c.alto, onSurfaceVariant = c.tenue)
            else lightColorScheme(primary = c.luce, background = c.fondo, surface = c.piano, onSurface = c.testo, surfaceContainerHigh = c.piano, onSurfaceVariant = c.tenue)
        MaterialTheme(s) { CompositionLocalProvider(LocalContentColor provides c.testo) { ProvideTextStyle(TextStyle(color = c.testo, fontFamily = Inter, fontSize = T.TESTO.sp, lineHeight = 30.sp, letterSpacing = 0.sp)) { contenuto() } } }
    }
}

/** Cosa racconta la linea di luce in cima allo schermo. */
sealed interface Luce { object Ferma : Luce; object Cerca : Luce; object Allarme : Luce; data class Gira(val destra: Boolean, val vicino: Float) : Luce }

/** La linea di luce: scorre mentre cerca il telefono, si accende dal lato della svolta, diventa rossa per un allarme della Golf. */
@Composable
fun LineaDiLuce(l: Luce, m: Modifier = Modifier) {
    val c = C
    val muove = l is Luce.Cerca || l is Luce.Gira
    val t = if (muove) rememberInfiniteTransition(label = "luce").animateFloat(0f, 1f, infiniteRepeatable(tween(if (l is Luce.Cerca) 2600 else 1100, easing = LinearEasing), RepeatMode.Restart), label = "t") else null
    Canvas(m.fillMaxWidth().height(5.dp)) {
        when (l) {
            Luce.Ferma -> drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.luce, Color.Transparent)))
            Luce.Allarme -> drawRect(c.rosso)
            Luce.Cerca -> { val x = (t!!.value * 1.6f - 0.3f) * size.width
                drawRect(c.alto); drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.luce, Color.Transparent), x - 220, x + 220)) }
            is Luce.Gira -> { val w = size.width * (0.2f + 0.3f * l.vicino); val da = if (l.destra) size.width - w else 0f
                drawRect(c.alto); drawRect(c.ambra.copy(alpha = 0.35f), Offset(da, 0f), Size(w, size.height))
                val p = if (l.destra) da + w * t!!.value else w * (1 - t!!.value)
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.ambra, Color.Transparent), p - w / 3, p + w / 3), Offset(da, 0f), Size(w, size.height)) }
        }
    }
}

/** Una scheda della schermata, ad angoli tondi sul fondo scuro. */
@Composable
fun Piano(m: Modifier = Modifier, onClick: (() -> Unit)? = null, contenuto: @Composable BoxScope.() -> Unit) =
    Box(m.clip(Scheda).background(C.piano).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier), content = contenuto)

@Composable
fun Titolo(t: String, m: Modifier = Modifier) = Text(t, m, fontSize = T.TITOLO.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold)
@Composable
fun Nota(t: String, m: Modifier = Modifier, colore: Color = C.tenue, righe: Int = 4) = Text(t, m, color = colore, fontSize = T.PICCOLO.sp, lineHeight = 26.sp, maxLines = righe, overflow = TextOverflow.Ellipsis)
@Composable
fun UnaRiga(t: String, dim: Int = T.TESTO, m: Modifier = Modifier, colore: Color = C.testo, peso: FontWeight = FontWeight.Normal) =
    Text(t, m, color = colore, fontSize = dim.sp, lineHeight = (dim * 1.25f).sp, fontWeight = peso, maxLines = 1, overflow = TextOverflow.Ellipsis)


/** Una riga che, se è lunga, rimpicciolisce da [dim] fino a [minimo] prima di tagliarsi: per i titoli dei brani. */
@Composable
fun RigaAdatta(t: String, dim: Int, minimo: Int, colore: Color = C.testo, peso: FontWeight = FontWeight.Normal, righe: Int = 1) {
    var s by remember(t, dim) { mutableStateOf(dim.toFloat()) }
    var pronta by remember(t, dim) { mutableStateOf(false) }
    Text(t, Modifier.drawWithContent { if (pronta) drawContent() }, color = colore, fontSize = s.sp, lineHeight = (s * 1.25f).sp, fontWeight = peso,
        maxLines = righe, softWrap = righe > 1, overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (it.hasVisualOverflow && s > minimo) s = maxOf(minimo.toFloat(), s - 1f) else pronta = true })
}

@Composable
fun Pulsante(t: String, m: Modifier = Modifier, icona: ImageVector? = null, principale: Boolean = true, attivo: Boolean = true, onClick: () -> Unit) {
    val colore = if (principale) Color.White else C.testo
    Row(m.heightIn(min = Dito).clip(Angoli).background(if (principale) C.blu else C.alto).clickable(attivo, role = Role.Button, onClick = onClick).alpha(if (attivo) 1f else 0.45f).padding(horizontal = 22.dp),
        Arrangement.Center, Alignment.CenterVertically) {
        icona?.let { Icon(it, null, Modifier.size(32.dp), tint = colore); Spacer(Modifier.width(12.dp)) }
        UnaRiga(t, colore = colore, peso = FontWeight.Medium)
    }
}

@Composable
fun Tasto(icona: ImageVector, nome: String, m: Modifier = Modifier, grande: Boolean = false, attivo: Boolean = true, onClick: () -> Unit) =
    Box(m.size(if (grande) 96.dp else Dito).clip(Tondo).background(if (grande) C.blu else Color.Transparent).clickable(attivo, role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icona, nome, Modifier.fillMaxSize(0.55f).alpha(if (attivo) 1f else 0.3f), tint = if (grande) Color.White else C.testo)
    }

/** Si aspetta una risposta del telefono: la barra, e dopo 10 s "Il telefono non ha risposto" con Riprova. Una [chiave] nuova riparte da capo. */
@Composable
fun Attendi(chiave: Any?, m: Modifier = Modifier.fillMaxWidth(), riprova: () -> Unit) {
    var giro by remember(chiave) { mutableIntStateOf(0) }
    var scaduto by remember(chiave, giro) { mutableStateOf(false) }
    LaunchedEffect(chiave, giro) { kotlinx.coroutines.delay(10_000); scaduto = true }
    if (!scaduto) LinearProgressIndicator(m, color = C.luce, trackColor = C.alto)
    else Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Nota("Il telefono non ha risposto.", Modifier.weight(1f, fill = false)); Pulsante("Riprova", principale = false) { riprova(); giro++ }
    }
}

/** Il colore delle scritte sopra l'azzurro attivo. */
val Colori.suLuce get() = if (scuro) fondo else Color.White

/** Comando che chiede di tenere premuto: si riempie di luce e parte alla fine. Chi usa la voce di Android lo attiva col doppio tocco. */
@Composable
fun TieniPremuto(t: String, icona: ImageVector, m: Modifier = Modifier, attivo: Boolean = true, fatto: () -> Unit) {
    val p = remember { Animatable(0f) }; val s = rememberCoroutineScope(); val c = C
    val fai by rememberUpdatedState(fatto)
    Row(m.heightIn(min = Dito).clip(Angoli).background(c.alto).drawBehind { if (p.value > 0f) drawRect(c.ambra, size = Size(size.width * p.value, size.height)) }.alpha(if (attivo) 1f else 0.45f)
        .semantics { contentDescription = "$t, tieni premuto"; if (attivo) onClick { fai(); true } }
        .pointerInput(attivo) { if (attivo) detectTapGestures(onPress = {
            val j = s.launch { p.animateTo(1f, tween(900, easing = LinearEasing)); fai(); p.snapTo(0f) }
            tryAwaitRelease(); if (p.value < 1f) { j.cancel(); s.launch { p.animateTo(0f, tween(150)) } }
        }) }.padding(horizontal = 14.dp), Arrangement.Center, Alignment.CenterVertically) {
        Icon(icona, null, Modifier.size(32.dp)); Spacer(Modifier.width(10.dp))
        UnaRiga(t, peso = FontWeight.Medium)        // "tieni premuto" lo dice il riempimento (e la voce di Android)
    }
}

@Composable
fun Scelte(voci: List<String>, scelta: Int, m: Modifier = Modifier, scegli: (Int) -> Unit) =
    Row(m.clip(Angoli).background(C.alto)) {
        voci.forEachIndexed { i, v ->
            Box(Modifier.weight(1f).height(Dito).padding(4.dp).clip(RoundedCornerShape(9.dp)).background(if (i == scelta) C.luce else Color.Transparent).selectable(i == scelta, role = Role.RadioButton) { scegli(i) }, Alignment.Center) {
                UnaRiga(v, colore = if (i == scelta) C.suLuce else C.testo, peso = FontWeight.Medium)
            }
        }
    }

@Composable
fun Interruttore(titolo: String, sotto: String, acceso: Boolean, cambia: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(acceso, role = Role.Switch, onValueChange = cambia).heightIn(min = Dito).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 20.dp)) { Text(titolo); Nota(sotto) }
        Switch(acceso, null, colors = SwitchDefaults.colors(checkedTrackColor = C.luce, checkedThumbColor = C.suLuce, uncheckedTrackColor = C.alto, uncheckedThumbColor = C.tenue, uncheckedBorderColor = C.tenue))
    }

/** Nome a sinistra, valore a destra. */
@Composable
fun RigaValore(nome: String, valore: String, colore: Color = C.testo) =
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        UnaRiga(nome, T.PICCOLO, Modifier.weight(1f).padding(end = 16.dp), C.tenue)
        Text(valore, style = Cifre, color = colore, fontSize = T.TESTO.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
