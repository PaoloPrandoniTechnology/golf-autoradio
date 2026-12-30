package org.prandoni.autoradio

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Cosa c'è su questa radio che chiude le app durante le soste, e dove si dice di non farlo: solo lettura, nel diario una volta per versione.
 * shortcut: serve finché non si sa se la radio ha un elenco di app protette, poi si toglie.
 */
object Soste {
    val PAROLE = Regex("duraspeed|white_?list|auto_?run|auto_?start|keep_?alive|suspend|quick_?boot|fast_?boot|(bg|background)_?(power|kill|app)|kill|sleep|reglink|factory|[._]ipo([._]|$)|[._]acc([._]|$)|navi", RegexOption.IGNORE_CASE)

    fun racconta(c: Context) {
        fun di(t: String, f: () -> List<String>) {
            val l = try { f() } catch (e: Exception) { listOf("$e") }
            righe(l.ifEmpty { listOf("niente") }).take(8).forEach { Servizio.diario("soste: $t: $it") }
        }
        di("proprietà") { ProcessBuilder("getprop").redirectErrorStream(true).start().inputStream.bufferedReader().readLines().filter { PAROLE.containsMatchIn(it) || "adb.tcp" in it || "build.display.id" in it } }
        di("file") { listOf("/system/etc", "/vendor/etc", "/oem", "/oem/etc", "/oem/app", "/product/etc").flatMap { File(it).listFiles().orEmpty().toList() }.filter { it.isFile && PAROLE.containsMatchIn(it.name) }
            .map { "$it = " + try { it.readText().take(600).replace('\n', ' ') } catch (e: Exception) { "illeggibile" } } }
        for (t in listOf("global", "system", "secure")) di("impostazioni $t") { c.contentResolver.query(Uri.parse("content://settings/$t"), arrayOf("name", "value"), null, null, null)!!.use { q ->
            generateSequence { if (q.moveToNext()) "${q.getString(0)}=${q.getString(1)?.take(80)}" else null }.filter { PAROLE.containsMatchIn(it.substringBefore('=')) }.toList() } }
        di("pagine") { c.packageManager.getInstalledPackages(PackageManager.GET_ACTIVITIES).flatMap { p -> p.activities.orEmpty().filter { it.exported && !it.packageName.startsWith("com.google.") && PAROLE.containsMatchIn(it.name) } }.map { "${it.packageName}/${it.name.removePrefix(it.packageName)}" } }
        di("app della radio") { c.packageManager.getInstalledPackages(0).map { it.packageName }.filterNot { it.startsWith("com.android.") || it.startsWith("com.google.") } }
        di("debug") { listOf("opzioni sviluppatore ${Settings.Global.getInt(c.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0)}", "adb ${Settings.Global.getInt(c.contentResolver, Settings.Global.ADB_ENABLED, 0)}",
            "porta 5555 " + try { Socket().use { it.connect(InetSocketAddress("127.0.0.1", 5555), 500) }; "aperta" } catch (_: Exception) { "chiusa" }) }
    }

    /** Le voci unite in righe da [n] caratteri al più: una voce lunga va a capo, non si perde. */
    fun righe(l: List<String>, n: Int = 380): List<String> = l.flatMap { it.chunked(n) }.fold(emptyList()) { r, v -> if (r.isNotEmpty() && r.last().length + v.length + 3 <= n) r.dropLast(1) + "${r.last()} | $v" else r + v }
}
