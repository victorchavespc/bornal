package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.ln

/** Onde está o trecho, para a pessoa abrir a página de onde ele saiu. */
@Serializable
sealed interface Procedencia {
    @Serializable @SerialName("guia") data class DeGuia(val guia: String, val secao: Int) : Procedencia
    @Serializable @SerialName("livro") data class DeLivro(val livro: String, val caminho: String) : Procedencia
    @Serializable @SerialName("documento") data class DeDocumento(val caminho: String, val pagina: Int) : Procedencia
}

/** Um pedaço de fonte. A IA só pode responder com o que está escrito nele. */
@Serializable
data class Passagem(val de: Procedencia, val titulo: String, val texto: String) {
    /** O título faz parte: "Não faça" muda o sentido do que vem embaixo. */
    val inteiro get() = "$titulo\n$texto"
}

/** Palavras que contam, sem acento e só com o radical: "queimaduras" e "queimei" caem juntas. */
internal object Termos {
    private val DE_PERGUNTA = ("eu ele ela nos voce voces isso isto esse essa este esta aquele aquela qual quais onde quanto quanta quantos quantas quem porque pra pro pelo pela seu sua " +
        "devo deve devem posso pode podem preciso precisa ser sou sao era tem ter tinha ha mais menos so ja ate entao aqui ali depois antes agora bem mal todo toda todos todas " +
        "melhor maneira jeito forma coisa caso acontece aconteceu saber sei ajuda ajudar vou vai ir ficar fica alguem pessoa gente ou nao nem e o a um uns umas the").split(' ').toSet()

    fun uteis(texto: String): List<String> = texto.palavras().filter { it.length > 1 && it !in BuscaDeGuias.VAZIAS && it !in DE_PERGUNTA }

    fun de(texto: String): List<String> = uteis(texto).map { Radical.portugues(it).let { r -> IGUAIS[r] ?: r } }

    /** Formas da mesma palavra que o radical não junta, e nomes do povo para a mesma coisa. Valem na busca e na conferência. */
    private val IGUAIS: Map<String, String> = """
        aas aspirina acetilsalicílico
        suor suar suando sua suado
        tremor tremer tremendo treme tremedeira
        sangue sangrar sangrando sangramento hemorragia sangra
        vômito vomitar vomitando vomitou vômitos
        cão cachorro cadela
        cobra serpente
        desacordado desmaiado inconsciente
        desmaio desmaiar desmaiou desmaia
        confuso confusa confusão
        remédio medicamento
        enchente alagamento inundação alagada alagado inundada
        avc derrame
        engolir engoliu ingeriu ingerir
        beber bebeu bebida bebendo
        diabetes diabético diabética
        respirar respira respiração respirando
        machucado ferimento ferida
        bebê nenê recém-nascido
        ferver ferva fervura fervendo
        queimadura queimar queimei queimou queimado
        convulsão convulsões convulsionando
        celular telefone
        fogueira fogo
        gelar gelo
        calor quente
    """.trimIndent().lines().flatMap { linha -> linha.palavras().map(Radical::portugues).let { grupo -> grupo.map { it to grupo.first() } } }.toMap()
}

/** Acha, nos guias e nas páginas dos livros, os trechos que respondem a uma pergunta feita com palavras do dia a dia. */
class BuscaDeTrechos(guias: List<Guia>) {
    private class Ficha(val guia: Guia, val vezes: Map<String, Double>, val fortes: Set<String>, val tamanho: Double, val secoes: List<Set<String>>)

    /** [parte]: quanto da pergunta o guia cobre, de 0 a 1. [noAssunto]: alguma palavra está no título ou nas palavras do guia. */
    data class Achado(val guia: Guia, val nota: Double, val parte: Double, val noAssunto: Boolean)

    private val fichas = guias.map { g ->
        val vezes = HashMap<String, Double>()
        fun somar(texto: String, peso: Double) = Termos.de(texto).forEach { vezes.merge(it, peso, Double::plus) }
        somar(g.titulo, 5.0); somar(g.palavras.joinToString(" "), 3.0); somar(g.resumo, 2.0)
        val secoes = g.secoes.map { it.emTexto() }
        secoes.forEach { somar(it, 1.0) }
        Ficha(g, vezes, (Termos.de(g.titulo) + Termos.de(g.palavras.joinToString(" "))).toSet(), secoes.sumOf { it.length }.toDouble(), g.secoes.map { Termos.de(it.titulo + " " + it.emTexto()).toSet() })
    }
    private val medio = fichas.sumOf { it.tamanho } / fichas.size.coerceAtLeast(1)
    private val emQuantos = HashMap<String, Int>().apply { fichas.forEach { f -> f.vezes.keys.forEach { merge(it, 1, Int::plus) } } }

    /** Só as palavras que interessam, para a busca dos livros. */
    fun consulta(pergunta: String): String = Termos.uteis(pergunta).joinToString(" ")

    // Palavra que não está em guia nenhum pesa como uma comum: "vovó" não pode esconder "infarto".
    private fun peso(termo: String): Double = ln(1 + fichas.size / (emQuantos[termo] ?: (fichas.size / 8)).coerceAtLeast(1).toDouble())

    fun guias(pergunta: String, maximo: Int = 5): List<Achado> {
        val termos = Termos.de(pergunta).distinct()
        if (termos.isEmpty()) return emptyList()
        val total = termos.sumOf(::peso)
        return fichas.mapNotNull { f ->
            val achados = termos.filter { it in f.vezes }
            if (achados.isEmpty()) return@mapNotNull null
            val bruta = achados.sumOf { t -> val v = f.vezes.getValue(t); peso(t) * v * 2.2 / (v + 1.2 * (0.6 + 0.4 * f.tamanho / medio)) * if (t in f.fortes) 1.7 else 1.0 }
            val parte = achados.sumOf(::peso) / total
            Achado(f.guia, bruta * (0.4 + 0.6 * parte), parte, achados.any { it in f.fortes })
        }.sortedByDescending { it.nota }.take(maximo)
    }

    /** O guia fixo que vem antes de qualquer resposta da IA. Os do socorro que não vem completam o de emergência, nunca tomam o lugar dele. */
    fun emergencia(pergunta: String): Guia? {
        val achados = guias(pergunta)
        val melhor = achados.firstOrNull { it.guia.tema != Tema.SEM_SOCORRO }?.takeIf { it.guia.emergencia && it.noAssunto && it.parte >= 0.34 } ?: return null
        // "Bateram na porta" lembra "bateu a cabeça", mas o guia de estranhos diz muito mais sobre a pergunta.
        return melhor.guia.takeIf { achados.first().nota < melhor.nota * MUITO_MAIS }
    }

    /**
     * O melhor guia vai inteiro, com o que fazer e o que não fazer. Dos seguintes, só as partes que tratam da pergunta.
     * A parte "Se o socorro não vem" entra com [semAjuda], ou quando fala da pergunta mais que todas as outras: lida sempre, ela tirava o 192 da resposta.
     */
    fun trechosDosGuias(pergunta: String, semAjuda: Boolean = dizQueEstaSo(pergunta), limite: Int = LETRAS_DOS_GUIAS): List<Passagem> {
        val urgente = emergencia(pergunta)
        val achados = guias(pergunta, 5).filter { it.parte >= if (it.noAssunto) 0.2 else 0.3 }
            .sortedWith(compareByDescending<Achado> { it.guia === urgente }.thenByDescending { if (it.noAssunto) it.nota * 1.5 else it.nota })
        val melhor = achados.firstOrNull() ?: return emptyList()
        val termos = Termos.de(pergunta).toSet()
        val escolhidos = mutableListOf<Passagem>(); var letras = 0
        for (achado in achados.filter { it.nota >= melhor.nota * if (it.noAssunto) 0.35 else 0.6 }.take(3)) {
            val ficha = fichas.first { it.guia === achado.guia }
            achado.guia.secoes.forEachIndexed { i, secao ->
                if (secao.sozinho && !semAjuda && quanto(secao, termos) <= achado.guia.secoes.filter { it !== secao }.maxOf { quanto(it, termos) }) return@forEachIndexed
                val essencial = achado.guia.emergencia && i < 2
                if (achado !== melhor && !essencial && ficha.secoes[i].none { it in termos }) return@forEachIndexed
                val trecho = Passagem(Procedencia.DeGuia(achado.guia.id, i), "${achado.guia.titulo}: ${secao.titulo}", secao.emTexto())
                if (letras + trecho.inteiro.length > limite) return@forEachIndexed
                letras += trecho.inteiro.length; escolhidos += trecho
            }
        }
        return escolhidos
    }

    private fun quanto(secao: Secao, termos: Set<String>): Double = Termos.de(secao.titulo + " " + secao.emTexto()).sumOf { if (it in termos) peso(it) else 0.0 }

    /** Das páginas que a busca do livro trouxe, os parágrafos que tratam mesmo do que foi perguntado. */
    fun trechosDasPaginas(pergunta: String, paginas: List<Passagem>, maximo: Int): List<Passagem> {
        val termos = Termos.de(pergunta).distinct()
        if (termos.isEmpty()) return emptyList()
        val total = termos.sumOf(::peso)
        return paginas.flatMap { pagina -> repartir(pagina.texto).map { pagina.copy(texto = it) } }
            .map { t -> val tem = Termos.de(t.texto).toSet(); val noTitulo = Termos.de(t.titulo).toSet(); t to termos.sumOf { if (it in tem) peso(it) else if (it in noTitulo) peso(it) * 0.8 else 0.0 } / total }
            .filter { it.second >= 0.6 }.sortedByDescending { it.second }.take(maximo).map { it.first }
    }

    companion object {
        private const val MUITO_MAIS = 1.8
        private val SEM_AJUDA = Regex(
            "\\bsem (nenhum |nenhuma )?(hospital|socorro|medico|samu|ajuda|ambulancia|bombeiros?|atendimento|resgate|posto)\\b|" +
                "\\b(nao|nem) (ha|tem|temos|existe|vem|chega|atende|funciona).{0,20}\\b(hospital|socorro|medico|samu|ajuda|ambulancia|resgate|ninguem)\\b|" +
                "\\b(hospital|socorro|medico|samu|ajuda|ambulancia|resgate)\\b.{0,20}\\b(nao|nunca) (vem|chega|atende|funciona|existe)|\\bisolad|\\bninguem (vem|atende|chega)|\\blonge d[eoa]",
        )

        /** A pergunta conta que não há socorro? */
        fun dizQueEstaSo(pergunta: String): Boolean = SEM_AJUDA.containsMatchIn(pergunta.semAcento())

        private const val HOJE = "(hoje|agora|amanha|ontem|(esta|essa|desta|dessa|nesta|nessa) (semana|noite|tarde|manha)|fim de semana|neste momento)"
        /** Só a pergunta sobre o céu: "o rio está subindo agora com a chuva" é pedido de ajuda. */
        private val DO_DIA = Regex(
            "\\bprevisao (do tempo|de chuva|para)\\b|\\b(vai|deve) (chover|esfriar|esquentar|gear|fazer (sol|frio|calor))\\b.{0,40}\\b$HOJE\\b|\\bcomo (esta|ta|vai estar|fica) o (tempo|clima)\\b|" +
                "\\btemperatura\\b.{0,60}\\b$HOJE\\b|\\b$HOJE\\b.{0,30}\\btemperatura\\b|" +
                "\\b(cotacao|noticias?|placar|manchetes?)\\b|\\b(dolar|euro|bitcoin|jogo|partida)\\b.{0,40}\\b$HOJE\\b|\\bquem (ganhou|venceu)\\b|\\bquanto (esta|ta) o (dolar|euro|bitcoin)\\b",
        )
        /** Temperatura do corpo não é previsão do tempo. */
        private val DE_GENTE = Regex("\\b(febre|corpo|bebe|crianca|filh[oa]|paciente|doente|idos[oa]|minha|meu|sinto|geladeira|comida|agua|ferid[oa]|tomar|tomei|dor)\\b")

        /** Só a internet sabe: tempo de hoje, cotação, notícia, placar. Procurar nos guias traria resposta sem nada a ver. */
        fun mudaTodoDia(pergunta: String): Boolean = pergunta.semAcento().let { DO_DIA.containsMatchIn(it) && !DE_GENTE.containsMatchIn(it) }

        const val LETRAS_DOS_GUIAS = 6_500
        private const val LETRAS_DO_PEDACO = 700

        internal fun repartir(texto: String): List<String> {
            val pedacos = mutableListOf<String>(); val atual = StringBuilder()
            for (paragrafo in texto.lines().map(String::trim).filter { it.length > 1 }) {
                if (atual.isNotEmpty() && atual.length + paragrafo.length > LETRAS_DO_PEDACO) { pedacos += atual.toString(); atual.clear() }
                if (atual.isNotEmpty()) atual.append('\n')
                atual.append(paragrafo.take(LETRAS_DO_PEDACO * 2))
            }
            if (atual.isNotEmpty()) pedacos += atual.toString()
            return pedacos
        }
    }
}

/** A seção como a IA e a conferência a leem. */
fun Secao.emTexto(): String = (texto + passos.indices.map { "${it + 1}. ${passoInteiro(it)}" } + itens.indices.map { "- ${itemInteiro(it)}" }).joinToString("\n")

/** O que se manda para a IA. */
object PedidoDaIa {
    const val NADA = "Não encontrei isso na biblioteca."
    /** Regras, trechos, pergunta e resposta cabem aqui com folga. */
    const val TOKENS = 4096

    val REGRAS = """
        Você é o assistente do Bornal, um aplicativo de sobrevivência que funciona sem internet. Responda em português do Brasil, com frases curtas e palavras simples.
        Regras, sem exceção:
        1. Use somente o que está escrito nos TRECHOS. Nunca acrescente nada que você saiba de outro lugar.
        2. Escreva um passo ou uma informação por linha, no máximo 8 linhas, sem título e sem negrito.
        3. Termine cada linha com o número do trecho de onde ela saiu, entre colchetes. Exemplo: Lave com água e sabão. [2]
        4. Prefira as mesmas palavras do trecho. Copie números, doses, tempos e telefones exatamente como estão.
        5. Se o trecho manda não fazer algo, escreva "Não" no começo da linha.
        6. Comece pelo que responde à pergunta. Deixe de fora os trechos que não tratam dela.
        7. Se os trechos não respondem à pergunta, escreva apenas: $NADA
    """.trimIndent()

    fun montar(pergunta: String, trechos: List<Passagem>): String = buildString {
        appendLine("TRECHOS")
        trechos.forEachIndexed { i, t -> appendLine(); appendLine("[${i + 1}] ${t.titulo}"); appendLine(t.texto) }
        appendLine(); append("PERGUNTA: ").append(pergunta.trim().replace(Regex("\\s+"), " ").take(500))
    }
}
