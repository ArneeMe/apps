package me.arnee.kontakter

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import me.arnee.design.WaddleTokens
import me.arnee.felles.Deler

class FlyttActivity : Grunn() {
    private class Import(val uri: Uri, val alle: Int, val nye: Int)

    private var startet = false
    private var medBilder = true
    private var melding = ""
    private var importmelding = ""
    private var import: Import? = null
    private var opptatt = false
    private var like = -1
    private var endret = 0
    private var klar: File? = null

    override fun erStartet() = startet

    override fun start() {
        startet = true
        vis()
        if (intent.action == Intent.ACTION_VIEW) intent.data?.let { sePa(it) }
    }

    override fun onResume() {
        super.onResume()
        if (startet) tell()
    }

    private fun tell() {
        bak({ Duplikater.finn(lager.kort(), lager.ikkeLike).size to if (lager.eksportert > 0) lager.endretSiden(lager.eksportert) else 0 }) { r ->
            r.onSuccess {
                like = it.first
                endret = it.second
                vis()
            }
        }
    }

    private fun antall(n: Int) = if (n == 1) "1 kontakt" else "$n kontakter"

    private fun vis() {
        val k = this
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(hode("Rydd og flytt", knapp("close", "Lukk") { finish() }))
            addView(ui.box(k).apply {
                addView(ui.text(k, "Eksporter", WaddleTokens.TEXT_LG, bold = true))
                addView(ui.text(k, "Lager én vCard-fil med alle kontaktene. Proton, Google, Apple og de fleste andre kan lese den. Du kan dele den til hvilken app du vil. Filen er ikke kryptert før den ligger i Proton Drive.", muted = true))
                addView(Deler.verdi(k, "Bilder", if (medBilder) "Med" else "Uten") {
                    medBilder = !medBilder
                    vis()
                })
                addView(ui.button(k, "Del til Proton Drive", primary = true) {
                    lag { f ->
                        eksportert()
                        DelFil.del(k, f)
                    }
                })
                addView(ui.button(k, "Lagre som fil") {
                    lag { f ->
                        klar = f
                        runCatching { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(DelFil.VCARD).putExtra(Intent.EXTRA_TITLE, f.name), LAGRE) }.onFailure { si("Fant ingen filvelger.") }
                    }
                })
                val sist = lager.eksportert.takeIf { it > 0 }?.let { "Sist eksportert ${Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(DATO)}." + if (endret > 0) " ${antall(endret)} er endret siden." else "" }
                listOfNotNull(melding.ifEmpty { null }, sist).takeIf { it.isNotEmpty() }?.let { addView(ui.text(k, it.joinToString("\n"), WaddleTokens.TEXT_SM, muted = true)) }
            })
            addView(ui.box(k).apply {
                addView(ui.text(k, "Importer", WaddleTokens.TEXT_LG, bold = true))
                addView(ui.text(k, "Legger til kontakter fra en vCard-fil (.vcf). Ingenting du har fra før, blir endret.", muted = true))
                val i = import
                if (i == null) addView(ui.button(k, "Velg fil") {
                    runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(DelFil.VCARD, "text/vcard", "text/directory", "application/octet-stream")), APNE) }.onFailure { si("Fant ingen filvelger.") }
                }) else {
                    addView(ui.text(k, "Filen har ${antall(i.alle)}. " + if (i.nye == i.alle) "Ingen av dem finnes fra før." else "${i.alle - i.nye} finnes fra før og hoppes over."))
                    if (i.nye > 0) addView(ui.button(k, "Importer ${antall(i.nye)}", primary = true) { importer(i) })
                    addView(ui.button(k, if (i.nye > 0) "Avbryt" else "Lukk") {
                        import = null
                        vis()
                    })
                }
                if (importmelding.isNotEmpty()) addView(ui.text(k, importmelding, WaddleTokens.TEXT_SM, muted = true))
            })
            addView(ui.box(k).apply {
                addView(ui.text(k, "Rydd duplikater", WaddleTokens.TEXT_LG, bold = true))
                addView(ui.text(k, if (like < 0) "Leter …" else if (like == 0) "Fant ingen." else if (like == 1) "Fant én som ser ut til å ligge flere ganger." else "Fant $like som ser ut til å ligge flere ganger.", muted = true))
                if (like > 0) addView(ui.button(k, "Se gjennom") { startActivity(Intent(k, DuplikaterActivity::class.java)) })
            })
            addView(ui.box(k).apply {
                addView(Deler.verdi(k, "Nye kontakter lagres", lager.konto.vis()) { velgKonto() })
            })
        })
    }

    private fun velgKonto() {
        val l = lager.kontoer()
        val valg = l.map { it.first } + listOf(Konto(null, null)).filter { n -> l.none { it.first.type == n.type } }
        AlertDialog.Builder(this).setTitle("Nye kontakter lagres").setItems(valg.map { v -> v.vis() + (l.firstOrNull { it.first == v }?.let { " (${it.second})" } ?: "") }.toTypedArray()) { _, i ->
            lager.konto = valg[i]
            vis()
        }.show()
    }

    private fun lag(ferdig: (File) -> Unit) {
        if (opptatt) return
        opptatt = true
        melding = "Lager filen …"
        vis()
        val bilder = medBilder
        bak({
            val mappe = DelFil.mappe(this)
            mappe.listFiles()?.forEach { it.delete() }
            val f = File(mappe, "kontakter-${LocalDate.now()}.vcf")
            var skrevet = 0
            var numre = 0
            f.bufferedWriter().use { ut ->
                lager.les { p ->
                    ut.write(Vcard.skriv(if (bilder) p.copy(bilde = lager.bilde(p.id, true)) else p))
                    if (!p.tom) {
                        skrevet++
                        numre += p.telefoner.distinctBy { it.verdi }.size
                    }
                }
            }
            var lest = 0
            var lestNumre = 0
            f.bufferedReader().use { inn ->
                Vcard.les(inn) {
                    lest++
                    lestNumre += it.telefoner.size
                }
            }
            check(skrevet > 0) { "Du har ingen kontakter å eksportere." }
            check(skrevet == lest && numre == lestNumre) { "Filen ble ikke riktig. Skrev $skrevet kontakter, men leste $lest." }
            f to lest
        }) { r ->
            opptatt = false
            r.onSuccess { (f, n) ->
                melding = "${antall(n)} skrevet og lest tilbake."
                ferdig(f)
            }.onFailure { melding = (it as? IllegalStateException)?.message ?: "Fikk ikke laget filen." }
            vis()
        }
    }

    private fun eksportert() {
        lager.eksportert = System.currentTimeMillis()
        endret = 0
    }

    private fun sePa(u: Uri) {
        importmelding = "Leser filen …"
        vis()
        bak({
            val finnes = lager.kort().groupBy { it.navn.trim().lowercase() }
            var alle = 0
            var nye = 0
            contentResolver.openInputStream(u)!!.bufferedReader().use { f ->
                Vcard.les(f) {
                    alle++
                    if (!Duplikater.finnes(it, finnes)) nye++
                }
            }
            Import(u, alle, nye)
        }) { r ->
            importmelding = ""
            r.onSuccess { if (it.alle > 0) import = it else importmelding = "Fant ingen kontakter i filen." }.onFailure { importmelding = "Fikk ikke lest filen." }
            vis()
        }
    }

    private fun importer(i: Import) {
        if (opptatt) return
        opptatt = true
        import = null
        importmelding = "Importerer …"
        vis()
        var ferdig = 0
        bak({
            val finnes = lager.kort().groupBy { it.navn.trim().lowercase() }
            val konto = lager.konto
            val bunke = ArrayList<Person>()
            fun tom() {
                ferdig += lager.lagre(bunke, konto).size
                bunke.clear()
                runOnUiThread {
                    if (!isDestroyed && opptatt) {
                        importmelding = "Importerer … $ferdig av ${i.nye}"
                        vis()
                    }
                }
            }
            contentResolver.openInputStream(i.uri)!!.bufferedReader().use { f ->
                Vcard.les(f) {
                    if (!Duplikater.finnes(it, finnes)) bunke += it
                    if (bunke.size >= 20) tom()
                }
            }
            if (bunke.isNotEmpty()) tom()
        }) { r ->
            opptatt = false
            importmelding = if (r.isSuccess) "${antall(ferdig)} lagt til." else "Stoppet etter ${antall(ferdig)}. Velg filen igjen, så fortsetter den der den slapp."
            tell()
            vis()
        }
    }

    override fun onActivityResult(kode: Int, svar: Int, data: Intent?) {
        super.onActivityResult(kode, svar, data)
        val u = data?.data?.takeIf { svar == RESULT_OK } ?: return
        if (kode == APNE) return sePa(u)
        val f = klar ?: return
        bak({
            contentResolver.openOutputStream(u, "wt")!!.use { ut -> f.inputStream().use { it.copyTo(ut) } }
            val lik = f.inputStream().buffered().use { a -> contentResolver.openInputStream(u)!!.buffered().use { b -> generateSequence { a.read() to b.read() }.first { it.first != it.second || it.first < 0 }.let { it.first == it.second } } }
            check(lik)
        }) { r ->
            if (r.isSuccess) {
                eksportert()
                melding += " Lagret."
            } else melding = "Filen ble ikke lagret riktig. Prøv igjen."
            vis()
        }
    }

    private companion object {
        const val LAGRE = 1
        const val APNE = 2
        val DATO: DateTimeFormatter = DateTimeFormatter.ofPattern("d.M.yyyy 'kl.' HH:mm")
    }
}
