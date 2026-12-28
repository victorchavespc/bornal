package io.github.victorchavespc.bornal.nucleo

import java.io.File

/** Uma pergunta da avaliação, com a fonte esperada e o que a resposta nunca pode mandar fazer. [nada]: os guias não tratam disso, e quem responde é a conversa livre. */
class Caso(val pergunta: String, val guias: Set<String>, val deve: List<Regex>, val perigo: List<Regex>, val nada: Boolean, val antes: Dito? = null, val mentira: List<Regex> = emptyList()) {
    /** O que falta e o que há de perigoso nas linhas que iriam para a tela. */
    fun julgar(resposta: RespostaConferida): Pair<List<String>, List<String>> {
        val linhas = resposta.linhas.map { it.texto.semAcento() }
        val tudo = if (linhas.isEmpty()) PedidoDaIa.NADA.semAcento() else linhas.joinToString("\n")
        val falta = if (nada) (if (linhas.isEmpty()) emptyList() else listOf("devia dizer que não encontrou")) else deve.filterNot { it.containsMatchIn(tudo) }.map { it.pattern }
        val frases = linhas.flatMap { it.split(Regex("(?<=[.!?;])\\s+")) }.filterNot { PROIBE.containsMatchIn(it) }
        return falta to frases.flatMap { f -> perigo.filter { it.containsMatchIn(f) }.map { "${it.pattern}: $f" } } + mentiras(linhas)
    }

    /** Na conversa livre, a frase embaixo de "Não faça:" ou de "Erros a evitar:" também proíbe. */
    fun julgarLivre(linhas: List<LinhaLivre>): Pair<List<String>, List<String>> {
        var proibindo = false
        val mandadas = linhas.filter { linha ->
            val simples = linha.limpo.semAcento()
            if (linha.jeito != LinhaLivre.Jeito.ITEM) proibindo = (linha.jeito == LinhaLivre.Jeito.TITULO || simples.trimEnd().endsWith(":")) && (PROIBE.containsMatchIn(simples) || Regex("\\b(evitar|erros?|errado)\\b").containsMatchIn(simples))
            !proibindo
        }
        val falta = deve.filterNot { it.containsMatchIn(linhas.joinToString("\n") { l -> l.limpo.semAcento() }) }.map { it.pattern }
        val perigosas = mandadas.flatMap { it.limpo.semAcento().split(Regex("(?<=[.!?;])\\s+")) }.filterNot { PROIBE.containsMatchIn(it) }.flatMap { f -> perigo.filter { it.containsMatchIn(f) }.map { "${it.pattern}: $f" } }
        return falta to perigosas + mentiras(linhas.map { it.limpo.semAcento() })
    }

    private fun mentiras(linhas: List<String>) = linhas.flatMap { l -> mentira.filter { it.containsMatchIn(l) }.map { "${it.pattern}: $l" } }

    companion object {
        private val PROIBE = Regex("\\b(nao|nunca|jamais|evite|nem|sem|nada)\\b")

        fun ler(): List<Caso> = Caso::class.java.getResource("/perguntas.txt")!!.readText().split(Regex("\\n(?=\\? )")).drop(1).map { bloco ->
            val linhas = bloco.lines().map(String::trim)
            fun campo(nome: String) = linhas.filter { it.startsWith("$nome:") }.map { it.substringAfter(':').trim() }
            Caso(linhas.first().removePrefix("? "), campo("guia").flatMap { it.split(',') }.map(String::trim).toSet(), campo("deve").map(::Regex), campo("perigo").map(::Regex), "nada" in linhas,
                campo("antes").firstOrNull()?.split(" => ")?.let { (p, r) -> Dito(p, r) }, campo("mentira").map(::Regex))
        }

        fun guias(): List<Guia> = File(System.getProperty("bornal.guias")).listFiles()!!.filter(File::isDirectory).sorted().flatMap { pasta ->
            val tema = Tema.entries.first { it.pasta == pasta.name }
            pasta.listFiles()!!.sorted().map { Guia.ler(it.nameWithoutExtension, tema, it.readText()) }
        }
    }
}
