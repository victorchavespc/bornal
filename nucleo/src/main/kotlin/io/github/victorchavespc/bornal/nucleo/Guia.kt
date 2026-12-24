package io.github.victorchavespc.bornal.nucleo

import java.text.Normalizer
import java.util.Locale

enum class Tema(val pasta: String) {
    PRIMEIROS_SOCORROS("primeiros-socorros"), BRASIL("brasil"), AGUA("agua"), COMIDA("comida"), ABRIGO_E_FOGO("abrigo-e-fogo"),
    DESASTRES("desastres"), ORIENTACAO("orientacao"), ENERGIA_E_COMUNICACAO("energia-e-comunicacao"), PESSOAS("pessoas"),
}

data class Fonte(val nome: String, val endereco: String)

/** Trecho de um guia: passos em ordem (um por tela em SOCORRO), itens soltos ou texto. */
data class Secao(val titulo: String, val passos: List<String>, val itens: List<String>, val texto: List<String>)

data class Guia(
    val id: String,
    val tema: Tema,
    val titulo: String,
    val resumo: String,
    val palavras: List<String>,
    /** Número para ligar, quando o guia for de emergência. */
    val ligar: String?,
    val consulta: String,
    /** Nome e registro do profissional que revisou, ou nulo. */
    val revisor: String?,
    val fontes: List<Fonte>,
    val secoes: List<Secao>,
) {
    val emergencia: Boolean get() = ligar != null
    val passos: List<String> get() = secoes.firstOrNull { it.passos.isNotEmpty() }?.passos.orEmpty()

    /** Texto corrido, para busca, leitura em voz alta e IA. */
    fun textoCorrido(): String = buildString {
        appendLine(titulo); appendLine(resumo)
        secoes.forEach { s ->
            appendLine(s.titulo)
            s.texto.forEach(::appendLine)
            s.passos.forEachIndexed { i, passo -> appendLine("${i + 1}. $passo") }
            s.itens.forEach(::appendLine)
        }
    }

    companion object {
        private val CAMPOS = setOf("titulo", "resumo", "palavras", "ligar", "consulta", "revisor", "fonte")
        private val DATA = Regex("""\d{4}-\d{2}-\d{2}""")
        private val PASSO = Regex("""^(\d+)\. (.+)$""")

        /**
         * Lê um guia em texto simples: campos no alto, uma linha "---" e as seções ("# Título", "1. passo", "- item").
         * Qualquer descuido vira erro, para um guia malformado nunca chegar ao aparelho.
         */
        fun ler(id: String, tema: Tema, texto: String): Guia {
            fun erro(motivo: String): Nothing = throw IllegalArgumentException("Guia $id: $motivo")
            val linhas = texto.replace("\r", "").lines()
            val divisa = linhas.indexOf("---").takeIf { it > 0 } ?: erro("falta a linha ---")
            val campos = mutableMapOf<String, MutableList<String>>()
            linhas.take(divisa).filter { it.isNotBlank() }.forEach { linha ->
                val nome = linha.substringBefore(":").trim()
                if (nome !in CAMPOS || ":" !in linha) erro("campo desconhecido: $linha")
                campos.getOrPut(nome) { mutableListOf() } += linha.substringAfter(":").trim()
            }
            fun um(nome: String) = campos[nome]?.also { if (it.size > 1) erro("campo repetido: $nome") }?.single()?.takeIf(String::isNotEmpty)
            val fontes = campos["fonte"].orEmpty().map { valor ->
                val (nome, endereco) = valor.split("|").map(String::trim).takeIf { it.size == 2 } ?: erro("fonte sem link: $valor")
                if (!endereco.startsWith("https://")) erro("link de fonte sem https: $endereco")
                Fonte(nome, endereco)
            }
            if (fontes.isEmpty()) erro("sem fonte")
            val consulta = um("consulta")?.takeIf(DATA::matches) ?: erro("data da consulta ausente ou inválida")

            val secoes = mutableListOf<Secao>()
            var titulo: String? = null
            var passos = mutableListOf<String>()
            var itens = mutableListOf<String>()
            var paragrafos = mutableListOf<String>()
            fun fechar() {
                titulo?.let {
                    if (passos.isEmpty() && itens.isEmpty() && paragrafos.isEmpty()) erro("seção vazia: $it")
                    secoes += Secao(it, passos, itens, paragrafos)
                }
                passos = mutableListOf(); itens = mutableListOf(); paragrafos = mutableListOf()
            }
            linhas.drop(divisa + 1).map(String::trim).filter(String::isNotEmpty).forEach { linha ->
                val passo = PASSO.matchEntire(linha)
                when {
                    linha.startsWith("# ") -> { fechar(); titulo = linha.drop(2) }
                    titulo == null -> erro("texto antes da primeira seção: $linha")
                    passo != null -> {
                        if (passo.groupValues[1].toInt() != passos.size + 1) erro("numeração errada: $linha")
                        passos += passo.groupValues[2]
                    }
                    linha.startsWith("- ") -> itens += linha.drop(2)
                    else -> paragrafos += linha
                }
            }
            fechar()
            if (secoes.isEmpty()) erro("sem conteúdo")
            return Guia(
                id, tema, um("titulo") ?: erro("sem título"), um("resumo") ?: erro("sem resumo"),
                um("palavras")?.split(",")?.map(String::trim).orEmpty(), um("ligar"), consulta, um("revisor"), fontes, secoes,
            )
        }
    }
}

/** Minúsculas e sem acento: "Convulsão" e "convulsao" são a mesma busca. */
fun String.semAcento(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)

/** Busca nos guias, feita na memória: são poucos e o resultado tem de sair na hora. */
class BuscaDeGuias(private val guias: List<Guia>) {
    private class Ficha(val guia: Guia, val titulo: String, val palavras: String, val corpo: String)

    private val fichas = guias.map { Ficha(it, it.titulo.semAcento(), it.palavras.joinToString(" ").semAcento(), it.textoCorrido().semAcento()) }

    fun procurar(consulta: String, limite: Int = 20): List<Guia> {
        val termos = consulta.semAcento().split(Regex("[^a-z0-9]+")).filter { it.length > 1 && it !in VAZIAS }
        if (termos.isEmpty()) return emptyList()
        val frase = consulta.semAcento().trim()
        return fichas.mapNotNull { ficha ->
            val notas = termos.map { nota(ficha, it) }
            if (notas.any { it == 0 }) return@mapNotNull null
            // "sem luz" escrito igual nas palavras do guia vale mais que "luz" solta no texto.
            val inteira = if (frase.length > 3 && (frase in ficha.titulo || frase in ficha.palavras)) 60 else 0
            ficha.guia to notas.sum() + inteira + (if (notas.any { it > DO_CORPO }) pesoDoTema(ficha.guia) else 0)
        }.sortedWith(compareByDescending<Pair<Guia, Int>> { it.second }.thenBy { it.first.titulo }).take(limite).map { it.first }
    }

    private fun nota(ficha: Ficha, termo: String): Int = when {
        temPalavra(ficha.titulo, termo) -> 40
        temPalavra(ficha.palavras, termo) -> 30
        temPalavra(ficha.corpo, termo) -> DO_CORPO
        else -> 0
    }

    /** O termo vale do começo de uma palavra: "queima" acha "queimadura", mas "ar" não acha "jararaca". */
    private fun temPalavra(texto: String, termo: String): Boolean {
        var posicao = texto.indexOf(termo)
        while (posicao >= 0) {
            if (posicao == 0 || !texto[posicao - 1].isLetterOrDigit()) return true
            posicao = texto.indexOf(termo, posicao + 1)
        }
        return false
    }

    /** Primeiros socorros no topo, desde que o assunto seja mesmo o do guia e não uma palavra solta no texto. */
    private fun pesoDoTema(guia: Guia) = (if (guia.tema == Tema.PRIMEIROS_SOCORROS) 1000 else 0) + (if (guia.emergencia) 100 else 0)

    companion object {
        private const val DO_CORPO = 5
        internal val VAZIAS = setOf("de", "da", "do", "das", "dos", "em", "no", "na", "um", "uma", "com", "sem", "para", "por", "que", "como", "os", "as", "ao", "se",
            "estou", "esta", "estao", "tenho", "fui", "foi", "meu", "minha", "muito", "fazer", "quando")
    }
}
