package me.arnee.notater

import android.content.Context
import java.io.File

class Oppgave(val tekst: String, val ferdig: Boolean)

object Lager {

    private fun mappe(context: Context) = File(context.filesDir, "notater").apply { mkdirs() }

    private fun oppgaveFil(context: Context) = File(context.filesDir, "oppgaver.txt")

    fun notater(context: Context): List<File> =
        mappe(context).listFiles { f -> f.name.endsWith(".txt") }?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun nyttNotat(context: Context, tekst: String = ""): File =
        File(mappe(context), "${System.currentTimeMillis()}.txt").apply { writeText(tekst) }

    fun notat(context: Context, navn: String) = File(mappe(context), navn)

    private val titler = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()

    fun tittel(fil: File): String {
        val endret = "${fil.lastModified()}:${fil.length()}"
        titler[fil.path]?.takeIf { it.first == endret }?.let { return it.second }
        val tittel = fil.bufferedReader().useLines { l -> l.map { it.trim() }.firstOrNull { it.isNotEmpty() } } ?: "Tomt notat"
        titler[fil.path] = endret to tittel
        return tittel
    }

    private const val DAGER = 30
    var sistSlettet: String? = null

    private fun slettet(context: Context) = File(context.filesDir, "slettet").apply { mkdirs() }

    fun slettede(context: Context): List<File> {
        val grense = System.currentTimeMillis() - DAGER * 86_400_000L
        val (gamle, igjen) = slettet(context).listFiles().orEmpty().partition { it.lastModified() < grense }
        gamle.forEach { it.delete() }
        return igjen.sortedByDescending { it.lastModified() }
    }

    fun slett(context: Context, fil: File, tekst: String) {
        if (tekst.isNotBlank()) {
            File(slettet(context), fil.name).writeText(tekst)
            sistSlettet = fil.name
        }
        fil.delete()
    }

    fun hentTilbake(context: Context, navn: String) {
        val fra = File(slettet(context), navn)
        if (!fra.exists()) return
        notat(context, navn).writeText(fra.readText())
        fra.delete()
        if (sistSlettet == navn) sistSlettet = null
    }

    fun treff(tekst: String, sok: String): String? {
        val ord = sok.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        val liten = tekst.lowercase()
        if (ord.isEmpty() || ord.any { it !in liten }) return null
        return tekst.lines().map { it.trim() }.filter { it.isNotEmpty() }.drop(1).firstOrNull { l -> ord.any { it in l.lowercase() } }.orEmpty()
    }

    fun oppgaver(context: Context): List<Oppgave> {
        val fil = oppgaveFil(context)
        if (!fil.exists()) return emptyList()
        return fil.readLines().filter { it.length > 2 }.map { Oppgave(it.substring(2), it.startsWith("x ")) }
    }

    fun lagre(context: Context, oppgaver: List<Oppgave>) {
        oppgaveFil(context).writeText(oppgaver.joinToString("") { (if (it.ferdig) "x " else "- ") + it.tekst + "\n" })
    }

    fun leggTil(context: Context, tekst: String) = lagre(context, oppgaver(context) + Oppgave(tekst, false))

    fun veksle(context: Context, indeks: Int) =
        lagre(context, oppgaver(context).mapIndexed { i, o -> if (i == indeks) Oppgave(o.tekst, !o.ferdig) else o })

    fun endre(context: Context, indeks: Int, tekst: String) =
        lagre(context, oppgaver(context).mapIndexed { i, o -> if (i == indeks) Oppgave(tekst, o.ferdig) else o })

    fun fjernFerdige(context: Context) = lagre(context, oppgaver(context).filter { !it.ferdig })
}
