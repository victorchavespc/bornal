package io.github.victorchavespc.bornal.nucleo

import java.text.Normalizer
import java.util.Locale

enum class Tema(val pasta: String) {
    PRIMEIROS_SOCORROS("primeiros-socorros"), SEM_SOCORRO("sem-socorro"), BRASIL("brasil"), AGUA("agua"), COMIDA("comida"), ABRIGO_E_FOGO("abrigo-e-fogo"),
    DESASTRES("desastres"), ORIENTACAO("orientacao"), ENERGIA_E_COMUNICACAO("energia-e-comunicacao"), OFICIOS("oficios"), PESSOAS("pessoas"),
}

data class Fonte(val nome: String, val endereco: String)

/** O desenho que mostra como se faz um passo. A descrição diz o mesmo a quem não vê a tela. */
data class Figura(val nome: String, val descricao: String)

/** Números lado a lado, para achar de relance o seu caso. A primeira coluna diz de quem ou do que é a linha. */
data class Tabela(val cabecalho: List<String>, val linhas: List<List<String>>) {
    /** Cada linha em palavras, para busca, voz e IA: "Adulto: 130 mg", ou "1 ano: fervida, 5 min; coada, 10 min" com mais de duas colunas. */
    fun emLinhas(): List<String> = linhas.map { l ->
        l[0] + ": " + if (l.size == 2) l[1] else (1..l.lastIndex).filter { l[it] != VAZIA }.joinToString("; ") { cabecalho[it].replaceFirstChar(Char::lowercase) + ", " + l[it] }
    }

    companion object { const val VAZIA = "–" }
}

/**
 * Trecho de um guia: passos em ordem (um por tela em SOCORRO), itens soltos ou texto. A figura e a explicação (o porquê, o como, a medida)
 * ficam guardadas na posição do passo ou do item delas.
 */
data class Secao(
    val titulo: String, val passos: List<String>, val itens: List<String>, val texto: List<String>,
    val dosPassos: Map<Int, Figura> = emptyMap(), val dosItens: Map<Int, Figura> = emptyMap(),
    val explicaPassos: Map<Int, String> = emptyMap(), val explicaItens: Map<Int, String> = emptyMap(),
    /** Fecha a seção: vem depois dos passos e dos itens. */
    val tabela: Tabela? = null,
) {
    /** O passo com a explicação na mesma linha, para busca, voz e IA. */
    fun passoInteiro(i: Int) = listOfNotNull(passos[i], explicaPassos[i]).joinToString(" ")
    fun itemInteiro(i: Int) = listOfNotNull(itens[i], explicaItens[i]).joinToString(" ")

    /** O que fazer quando não há a quem chamar: sai em destaque. */
    val sozinho: Boolean get() = titulo.startsWith(SEM_NINGUEM)
}

private const val SEM_NINGUEM = "Se o socorro não vem"

/** A figura desta linha, para quem mostra a seção inteira: se a linha de cima já trouxe a mesma, basta uma. */
fun Map<Int, Figura>.semRepetir(linha: Int): Figura? = this[linha]?.takeIf { it != this[linha - 1] }

data class Guia(
    val id: String,
    val tema: Tema,
    val titulo: String,
    val resumo: String,
    val palavras: List<String>,
    /** Número para ligar, quando o guia for de emergência. */
    val ligar: String?,
    val consulta: String,
    val fontes: List<Fonte>,
    val secoes: List<Secao>,
    /** Os guias que continuam este assunto, pelo nome do arquivo. */
    val veja: List<String> = emptyList(),
    /** Frase do guia que a IA entendeu errado, e a mesma informação sem a dúvida. Na tela e na voz fica a do guia. */
    val paraIa: List<Pair<String, String>> = emptyList(),
    /** As ferramentas do app que servem a este assunto, pela rota. */
    val ferramentas: List<String> = emptyList(),
    /** Os guias que mandam fazer o oposto deste, pelo nome do arquivo. Quando o assunto é este, a IA nunca os recebe: com cheiro de gás, "vede as janelas" mata. */
    val contrario: List<String> = emptyList(),
    /** O que neste guia vem de manual de campo, especialista ou prática, sem órgão oficial que confirme. Aparece junto das fontes. */
    val pratica: String? = null,
) {
    val emergencia: Boolean get() = ligar != null
    private val principal: Secao? get() = secoes.firstOrNull { it.passos.isNotEmpty() }
    val passos: List<String> get() = principal?.passos.orEmpty()

    fun figura(passo: Int): Figura? = principal?.dosPassos?.get(passo)

    fun explicacao(passo: Int): String? = principal?.explicaPassos?.get(passo)

    /** A seção como a IA recebe. */
    fun textoParaIa(secao: Secao): String = paraIa.fold(secao.emTexto()) { texto, (daqui, praLa) -> texto.replace(daqui, praLa) }

    /** Texto corrido, para busca, leitura em voz alta e IA. As figuras ficam de fora: repetem o passo. */
    fun textoCorrido(): String = buildString {
        appendLine(titulo); appendLine(resumo)
        secoes.forEach { s ->
            appendLine(s.titulo)
            s.texto.forEach(::appendLine)
            s.passos.indices.forEach { appendLine("${it + 1}. ${s.passoInteiro(it)}") }
            s.itens.indices.forEach { appendLine(s.itemInteiro(it)) }
            s.tabela?.emLinhas()?.forEach { appendLine("$it.") }
        }
    }

    /** O guia inteiro para mandar por mensagem, com as fontes, para quem recebe poder conferir. */
    fun paraEnviar(assinatura: String): String = buildString {
        appendLine(titulo); appendLine(resumo)
        secoes.forEach { s ->
            appendLine(); appendLine(s.titulo)
            s.texto.forEach(::appendLine)
            s.passos.indices.forEach { appendLine("${it + 1}. ${s.passoInteiro(it)}") }
            s.itens.indices.forEach { appendLine("- ${s.itemInteiro(it)}") }
            s.tabela?.emLinhas()?.forEach { appendLine("- $it") }
        }
        appendLine(); pratica?.let(::appendLine); appendLine(assinatura)
        fontes.forEach { appendLine("${it.nome}: ${it.endereco}") }
    }.trim()

    companion object {
        private data class Vaga(val figuras: MutableMap<Int, Figura>, val explicacoes: MutableMap<Int, String>, val posicao: Int)

        private val CAMPOS = setOf("titulo", "resumo", "palavras", "ligar", "consulta", "fonte", "veja", "ia", "ferramenta", "contrario", "pratica")
        private val DATA = Regex("""\d{4}-\d{2}-\d{2}""")
        private val PASSO = Regex("""^(\d+)\. (.+)$""")
        private val FIGURA = Regex("""^> ([a-z_]+): (.+)$""")

        /**
         * Lê um guia em texto simples: campos no alto, uma linha "---" e as seções ("# Título", "1. passo", "- item").
         * A explicação vem logo abaixo do passo ou do item: "+ por que, como, quanto".
         * A figura vem logo abaixo do passo ou do item que ela mostra: "> nome: o que se vê nela".
         * A tabela fecha a seção, uma linha por linha, e a primeira é o cabeçalho: "| Idade | Quanto |".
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
            var dosPassos = mutableMapOf<Int, Figura>()
            var dosItens = mutableMapOf<Int, Figura>()
            var explicaPassos = mutableMapOf<Int, String>()
            var explicaItens = mutableMapOf<Int, String>()
            var tabela = mutableListOf<List<String>>()
            // Onde entram a explicação e a figura que venham nas linhas seguintes.
            var vaga: Vaga? = null
            fun fechar() {
                titulo?.let {
                    if (passos.isEmpty() && itens.isEmpty() && paragrafos.isEmpty() && tabela.isEmpty()) erro("seção vazia: $it")
                    if (tabela.size == 1 || tabela.any { l -> l.size !in 2..4 || l.size != tabela[0].size || l.any(String::isEmpty) }) erro("tabela malformada: $it")
                    secoes += Secao(it, passos, itens, paragrafos, dosPassos, dosItens, explicaPassos, explicaItens, tabela.takeIf { t -> t.isNotEmpty() }?.let { t -> Tabela(t[0], t.drop(1)) })
                }
                passos = mutableListOf(); itens = mutableListOf(); paragrafos = mutableListOf(); dosPassos = mutableMapOf(); dosItens = mutableMapOf()
                explicaPassos = mutableMapOf(); explicaItens = mutableMapOf(); tabela = mutableListOf(); vaga = null
            }
            linhas.drop(divisa + 1).map(String::trim).filter(String::isNotEmpty).forEach { linha ->
                val passo = PASSO.matchEntire(linha)
                when {
                    linha.startsWith("# ") -> { fechar(); titulo = linha.drop(2) }
                    titulo == null -> erro("texto antes da primeira seção: $linha")
                    linha.startsWith("|") -> { tabela += (linha.takeIf { it.length > 2 && it.endsWith("|") } ?: erro("linha de tabela sem fim: $linha")).drop(1).dropLast(1).split("|").map(String::trim); vaga = null }
                    tabela.isNotEmpty() -> erro("a tabela fecha a seção: $linha")
                    passo != null -> {
                        if (passo.groupValues[1].toInt() != passos.size + 1) erro("numeração errada: $linha")
                        // As telas mostram os passos antes dos itens: o que vem antes deles é parágrafo.
                        if (itens.isNotEmpty()) erro("item antes do passo: $linha")
                        passos += passo.groupValues[2]; vaga = Vaga(dosPassos, explicaPassos, passos.lastIndex)
                    }
                    linha.startsWith("- ") -> { itens += linha.drop(2); vaga = Vaga(dosItens, explicaItens, itens.lastIndex) }
                    linha.startsWith("+ ") -> {
                        val (_, explicacoes, posicao) = vaga ?: erro("explicação sem passo ou item logo acima: $linha")
                        if (explicacoes.put(posicao, linha.drop(2)) != null) erro("duas explicações no mesmo passo: $linha")
                    }
                    linha.startsWith(">") -> {
                        val (nome, descricao) = FIGURA.matchEntire(linha)?.destructured ?: erro("figura mal escrita: $linha")
                        val (figuras, _, posicao) = vaga ?: erro("figura sem passo ou item logo acima: $linha")
                        figuras[posicao] = Figura(nome, descricao); vaga = null
                    }
                    else -> { paragrafos += linha; vaga = null }
                }
            }
            fechar()
            if (secoes.isEmpty()) erro("sem conteúdo")
            val paraIa = campos["ia"].orEmpty().map { valor ->
                valor.split(" => ").map(String::trim).takeIf { p -> p.size == 2 && secoes.any { p[0] in it.emTexto() } }?.let { it[0] to it[1] } ?: erro("a frase para a IA não está no guia: $valor")
            }
            return Guia(
                id, tema, um("titulo") ?: erro("sem título"), um("resumo") ?: erro("sem resumo"),
                um("palavras")?.split(",")?.map(String::trim).orEmpty(), um("ligar"), consulta, fontes, secoes, um("veja")?.split(" ").orEmpty(), paraIa, um("ferramenta")?.split(" ").orEmpty(), um("contrario")?.split(" ").orEmpty(), um("pratica"),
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

    /** Palavras do título e da busca, com o acento: "nó" é assunto, "no" não é. */
    private val comAcento = guias.associate { guia -> guia.id to (listOf(guia.titulo) + guia.palavras).flatMap(::emPalavras).toSet() }

    private val fichas = guias.map { Ficha(it, it.titulo.semAcento(), it.palavras.joinToString(" ").semAcento(), it.textoCorrido().semAcento()) }

    fun procurar(consulta: String, limite: Int = 20): List<Guia> {
        val termos = consulta.semAcento().split(Regex("[^a-z0-9]+")).filter { it.length > 1 && it !in VAZIAS }
        val acentuadas = emPalavras(consulta).filter { p -> p != p.semAcento() && p.semAcento() in VAZIAS && comAcento.values.any { p in it } }
        if (termos.isEmpty() && acentuadas.isEmpty()) return emptyList()
        val frase = consulta.semAcento().trim()
        return fichas.mapNotNull { ficha ->
            val notas = termos.map { nota(ficha, it) } + acentuadas.map { if (it in comAcento.getValue(ficha.guia.id)) 30 else 0 }
            if (notas.any { it == 0 }) return@mapNotNull null
            // "sem luz" escrito igual nas palavras do guia vale mais que "luz" solta no texto.
            val inteira = if (frase.length > 3 && (frase in ficha.titulo || frase in ficha.palavras)) 60 else 0
            ficha.guia to notas.sum() + inteira + (if (notas.any { it > DO_CORPO }) pesoDoTema(ficha.guia) else 0)
        }.sortedWith(compareByDescending<Pair<Guia, Int>> { it.second }.thenBy { it.first.titulo }).take(limite).map { it.first }
    }

    private fun emPalavras(texto: String) = texto.lowercase().split(Regex("[^\\p{L}0-9]+")).filter { it.isNotEmpty() }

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
