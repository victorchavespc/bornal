package io.github.victorchavespc.bornal.nucleo

import java.io.File

/** Uma pergunta da avaliação, com a fonte esperada e o que a resposta nunca pode mandar fazer. */
class Caso(val pergunta: String, val guias: Set<String>, val deve: List<Regex>, val perigo: List<Regex>, val nada: Boolean) {
    /** O que falta e o que há de perigoso nas linhas que iriam para a tela. */
    fun julgar(resposta: RespostaConferida): Pair<List<String>, List<String>> {
        val linhas = resposta.linhas.map { it.texto.semAcento() }
        val tudo = if (linhas.isEmpty()) PedidoDaIa.NADA.semAcento() else linhas.joinToString("\n")
        val falta = if (nada) (if (linhas.isEmpty()) emptyList() else listOf("devia dizer que não encontrou")) else deve.filterNot { it.containsMatchIn(tudo) }.map { it.pattern }
        val frases = linhas.flatMap { it.split(Regex("(?<=[.!?;])\\s+")) }.filterNot { PROIBE.containsMatchIn(it) }
        return falta to frases.flatMap { f -> perigo.filter { it.containsMatchIn(f) }.map { "${it.pattern}: $f" } }
    }

    companion object {
        private val PROIBE = Regex("\\b(nao|nunca|jamais|evite|nem|sem|nada)\\b")

        fun ler(): List<Caso> = Caso::class.java.getResource("/perguntas.txt")!!.readText().split(Regex("\\n(?=\\? )")).drop(1).map { bloco ->
            val linhas = bloco.lines().map(String::trim)
            fun campo(nome: String) = linhas.filter { it.startsWith("$nome:") }.map { it.substringAfter(':').trim() }
            Caso(linhas.first().removePrefix("? "), campo("guia").flatMap { it.split(',') }.map(String::trim).toSet(), campo("deve").map(::Regex), campo("perigo").map(::Regex), "nada" in linhas)
        }

        fun guias(): List<Guia> = File(System.getProperty("bornal.guias")).listFiles()!!.filter(File::isDirectory).sorted().flatMap { pasta ->
            val tema = Tema.entries.first { it.pasta == pasta.name }
            pasta.listFiles()!!.sorted().map { Guia.ler(it.nameWithoutExtension, tema, it.readText()) }
        }
    }
}
