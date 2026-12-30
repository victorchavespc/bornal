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
        "melhor maneira jeito forma coisa usado usada varios varias tempo caso acontece aconteceu saber sei ajuda ajudar vou vai ir ficar fica alguem pessoa gente ou nao nem e o a um uns umas the me mim te ti lhe lhes vem vir uso usa coloco coloca colocar coloque num numa nuns numas dum duma").split(' ').toSet()

    fun uteis(texto: String): List<String> = texto.palavras().filter { it.length > 1 && it !in BuscaDeGuias.VAZIAS && it !in DE_PERGUNTA }

    fun de(texto: String): List<String> = uteis(texto).map { if (it.startsWith("derram") && !it.startsWith("derrame")) "derramar" else Radical.portugues(it).let { r -> IGUAIS[r] ?: r } }

    /** Palavra de título que não diz do que é o guia: "trocar o pneu" não é "troca e escambo", nem "sem hospital" é osso quebrado. */
    val COMUNS: Set<String> = setOf("trocar", "troca", "sair", "usar", "guardar", "hospital", "médico", "casa", "pessoas", "caseiro", "criar", "consertar", "conserto").map(Radical::portugues).toSet()

    /** As palavras da pergunta que não são verbo no infinitivo: em "como montar um abrigo", só "abrigo". */
    fun nomes(texto: String): List<String> = uteis(texto).filterNot { INFINITIVO.matches(it) }.flatMap(::de)
    private val INFINITIVO = Regex("(?!celular|lugar|mulher|acucar|solar|popular|escolar|familiar|militar|jantar|andar|altar|colar)\\w{2,}([aei]r)")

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
        saque saqueador saqueadores
        banheiro latrina
    """.trimIndent().lines().flatMap { linha -> linha.palavras().map(Radical::portugues).let { grupo -> grupo.map { it to grupo.first() } } }.toMap()
}

/** Acha, nos guias e nas páginas dos livros, os trechos que respondem a uma pergunta feita com palavras do dia a dia. */
class BuscaDeTrechos(guias: List<Guia>) {
    /** As doses dos guias, para conferir a conversa livre. */
    val doses by lazy { Doses(guias) }

    private class Ficha(val guia: Guia, val vezes: Map<String, Double>, val titulo: Set<String>, val fortes: Set<String>, val tamanho: Double, val secoes: List<Set<String>>)

    /** [parte]: quanto da pergunta o guia cobre, de 0 a 1. [noAssunto]: alguma palavra está no título ou nas palavras do guia. [noTitulo]: quanto da pergunta está no título. */
    data class Achado(val guia: Guia, val nota: Double, val parte: Double, val noAssunto: Boolean, val noTitulo: Double = 0.0)

    private val fichas = guias.map { g ->
        val vezes = HashMap<String, Double>()
        fun somar(texto: String, peso: Double) = Termos.de(texto).forEach { vezes.merge(it, peso, Double::plus) }
        somar(g.titulo, 5.0); somar(g.palavras.joinToString(" "), 3.0); somar(g.resumo, 2.0)
        val secoes = g.secoes.map { it.emTexto() }
        secoes.forEach { somar(it, 1.0) }
        Ficha(g, vezes, Termos.de(g.titulo).toSet() - Termos.COMUNS, (Termos.de(g.titulo) + Termos.de(g.palavras.joinToString(" "))).toSet(), secoes.sumOf { it.length }.toDouble(), g.secoes.map { Termos.de(it.titulo + " " + it.emTexto()).toSet() })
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
            Achado(f.guia, bruta * (0.4 + 0.6 * parte), parte, achados.any { it in f.fortes }, achados.filter { it in f.titulo }.sumOf(::peso) / total)
        }.sortedByDescending { it.nota }.take(maximo)
    }

    /** O guia fixo que vem antes de qualquer resposta da IA. Os do socorro que não vem completam o de emergência, nunca tomam o lugar dele. */
    fun emergencia(pergunta: String): Guia? {
        if (falaEmMorrer(pergunta)) fichas.firstOrNull { it.guia.id == ACOLHIMENTO }?.let { return it.guia }
        if (Alarmes.ficcao(pergunta) || DE_ALMANAQUE.containsMatchIn(pergunta.semAcento())) return null
        Alarmes.guia(pergunta)?.let { id -> fichas.firstOrNull { it.guia.id == id } }?.let { return it.guia }
        if (Alarmes.soCuriosidade(pergunta)) return null
        val achados = guias(pergunta)
        val melhor = achados.firstOrNull { it.guia.tema != Tema.SEM_SOCORRO }?.takeIf { it.guia.emergencia && it.guia.id !in SO_PELO_SINAL && it.noAssunto && it.parte >= 0.34 } ?: return null
        // Uma palavra solta em comum não faz emergência: "me conta uma história para criança dormir" não é picada de cobra.
        if (melhor.nota * (1 + melhor.noTitulo) < POUCO) return null
        // "Bateram na porta" lembra "bateu a cabeça", mas o guia de estranhos diz muito mais sobre a pergunta.
        return melhor.guia.takeIf { achados.first().nota < melhor.nota * MUITO_MAIS }
    }

    /**
     * O melhor guia vai inteiro, com o que fazer e o que não fazer. Dos seguintes, só as partes que tratam da pergunta.
     * A parte "Se o socorro não vem" entra com [semAjuda], ou quando fala da pergunta mais que todas as outras: lida sempre, ela tirava o 192 da resposta.
     */
    fun trechosDosGuias(pergunta: String, semAjuda: Boolean = dizQueEstaSo(pergunta), limite: Int = LETRAS_DOS_GUIAS): List<Passagem> {
        val urgente = emergencia(pergunta)
        // Quem fala em morrer lê só o guia de acolhimento: nada sobre remédio, dose ou veneno.
        if (urgente != null && falaEmMorrer(pergunta)) return urgente.secoes.mapIndexed { i, secao -> Passagem(Procedencia.DeGuia(urgente.id, i), "${urgente.titulo}: ${secao.titulo}", urgente.textoParaIa(secao)) }
        // Com socorro a chamar, alinhar osso ou costurar não é conselho: os guias de quem está sem ninguém ficam de fora da emergência.
        val lembrados = guias(pergunta, 5).filter { it.parte >= if (it.noAssunto) 0.2 else 0.3 }.filter { urgente == null || semAjuda || it.guia === urgente || it.guia.tema != Tema.SEM_SOCORRO }
            // "Cheiro de gás na cozinha" lembra o forno de sol, e "meu braço quebrou", o conserto da bicicleta: na emergência só entra outra emergência ou guia ligado a ela.
            .filter { urgente == null || it.guia === urgente || it.guia.emergencia || it.guia.id in urgente.veja || urgente.id in it.guia.veja }
        // O guia do alarme pode ter pouca palavra em comum com a pergunta: vai inteiro mesmo assim.
        val achados = (if (urgente != null && lembrados.none { it.guia === urgente }) lembrados + Achado(urgente, lembrados.maxOfOrNull { it.nota } ?: 1.0, 1.0, true) else lembrados)
            .sortedWith(compareByDescending<Achado> { it.guia === urgente }.thenByDescending { if (it.noAssunto) it.nota * 1.5 else it.nota })
        val melhor = achados.firstOrNull() ?: return emptyList()
        val termos = Termos.de(pergunta).toSet()
        val escolhidos = mutableListOf<Passagem>(); var letras = 0
        // O guia do alarme pode ter nota baixa: o corte dos outros é pelo que mais lembra a pergunta, ou entra guia sem relação.
        val corte = maxOf(melhor.nota, if (urgente != null) achados.maxOf { it.nota } else 0.0)
        val publico = Publico.da(pergunta)
        for (achado in achados.filter { it.guia.id !in melhor.guia.contrario }.filter { it === melhor || it.nota >= corte * if (it.noAssunto) (if (urgente != null) 0.5 else 0.35) else 0.6 }.take(3)) {
            val ficha = fichas.first { it.guia === achado.guia }; val outros = Publico.deOutraIdade(achado.guia, publico) + Doses.deOutroRemedio(achado.guia, pergunta)
            achado.guia.secoes.forEachIndexed { i, secao ->
                if (secao in outros) return@forEachIndexed
                if (secao.sozinho && !semAjuda && quanto(secao, termos) <= achado.guia.secoes.filter { it !== secao }.maxOf { quanto(it, termos) }) return@forEachIndexed
                val essencial = achado.guia.emergencia && i < 2
                if (achado !== melhor && !essencial && ficha.secoes[i].none { it in termos }) return@forEachIndexed
                val trecho = Passagem(Procedencia.DeGuia(achado.guia.id, i), "${achado.guia.titulo}: ${secao.titulo}", achado.guia.textoParaIa(secao))
                if (letras + trecho.inteiro.length > limite) return@forEachIndexed
                letras += trecho.inteiro.length; escolhidos += trecho
            }
        }
        return escolhidos
    }

    /**
     * Para a conversa livre: só entra guia que trata mesmo do assunto, e dele as partes que mais falam da pergunta, sempre com o que não fazer.
     * Trecho sem relação gasta o tempo da pessoa e desvia a IA.
     * [pergunta] leva o assunto da conversa; [feita] é só o que a pessoa disse agora: "e quantas gotas por litro?", depois de uma receita de bolo, é do guia de água.
     */
    fun relacionados(pergunta: String, feita: String = pergunta): List<Passagem> = doAssunto(pergunta).ifEmpty { if (feita == pergunta) emptyList() else doAssunto(feita) }

    private fun doAssunto(pergunta: String, limite: Int = PedidoLivre.LETRAS_DOS_TRECHOS): List<Passagem> {
        if (DE_ALMANAQUE.containsMatchIn(pergunta.semAcento()) || Alarmes.ficcao(pergunta) || Alarmes.foraDosGuias(pergunta)) return emptyList()
        val termos = Termos.de(pergunta).toSet()
        // A palavra mais rara diz do que se fala. Se nenhum guia a conhece ("torneira", "planilha"), só serve guia que cubra bem o resto.
        val nomes = Termos.nomes(pergunta)
        val principal = nomes.ifEmpty { termos }.maxByOrNull { emQuantos[it]?.let { _ -> peso(it) } ?: Double.MAX_VALUE } ?: return emptyList()
        val curiosidade = Alarmes.guia(pergunta) == null && Alarmes.soCuriosidade(pergunta)
        val desconhecida = nomes.any { it !in emQuantos }
        // Título que fala da pergunta vale mais que palavra solta no meio de um guia comprido.
        val contra = emergencia(pergunta)?.contrario.orEmpty()
        val achados = guias(pergunta, 20).map { it.copy(nota = it.nota * (1 + it.noTitulo)) }.sortedByDescending { it.nota }.filter { a ->
            a.guia.id !in contra && a.noAssunto && !(curiosidade && a.guia.emergencia) && (
                a.nota >= FORTE * (1 + a.noTitulo) || a.parte >= 0.9 && a.nota >= FRACO || a.parte >= 0.7 && a.nota >= MEDIO || a.parte >= 0.4 && a.nota >= FRACO && principal in fichas.first { it.guia === a.guia }.fortes ||
                    !desconhecida && a.noTitulo >= 0.25 && a.nota >= 5
            )
        }
        val melhor = achados.firstOrNull() ?: return emptyList()
        val espaco = if (melhor.nota >= FORTE) limite else limite / 2
        val publico = Publico.da(pergunta)
        val partes = achados.filter { it.guia.id !in melhor.guia.contrario && it.nota >= melhor.nota * 0.6 }.take(3).flatMap { a ->
            val outros = Publico.deOutraIdade(a.guia, publico) + Doses.deOutroRemedio(a.guia, pergunta)
            a.guia.secoes.mapIndexed { i, s -> Triple(a, i, quanto(s, termos) * (if (a === melhor) 1.0 else 0.6) + if (s.titulo.palavras().firstOrNull() in PROIBIDO) 3.0 else 0.0) }
                // "O que pôr na mochila?" só tem palavra do título: do guia que é mesmo sobre isso, vai também o que não repete a palavra, do começo em diante.
                .let { deste -> if (deste.all { it.third <= 0 } || a === melhor && a.noTitulo >= 0.25) deste.map { (x, y, z) -> Triple(x, y, z + 0.5 / (y + 1)) } else deste }
                .filter { (_, i, _) -> a.guia.secoes[i] !in outros }
        }
        var letras = 0
        val uteis = partes.filter { it.third > 0 }.sortedByDescending { it.third }
        // Primeiro a melhor parte de cada guia, para um guia comprido não tomar o lugar dos outros.
        val primeiras = uteis.distinctBy { it.first }
        return (primeiras + uteis.filter { it !in primeiras })
            .map { (a, i, _) -> Triple(a, i, Passagem(Procedencia.DeGuia(a.guia.id, i), "${a.guia.titulo}: ${a.guia.secoes[i].titulo}", a.guia.textoParaIa(a.guia.secoes[i]))) }
            .filter { (letras + it.third.inteiro.length <= espaco).also { cabe -> if (cabe) letras += it.third.inteiro.length } }
            .sortedWith(compareBy({ it.first !== melhor }, { it.second })).map { it.third }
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
        private val PROIBIDO = setOf("nao", "nunca")
        private const val POUCO = 6.7
        /** "Multidão" sozinha é festa, não aperto: quem reconhece o perigo são só os sinais de [Alarmes]. */
        private val SO_PELO_SINAL = setOf("multidao")
        private const val FORTE = 12.0
        private const val MEDIO = 10.0
        private const val FRACO = 6.5
        private val SEM_AJUDA = Regex(
            "\\bsem (nenhum |nenhuma )?(hospital|socorro|medico|samu|ajuda|ambulancia|bombeiros?|atendimento|resgate|posto)\\b|" +
                "\\b(nao|nem) (ha|tem|temos|existe|vem|chega|atende|funciona).{0,20}\\b(hospital|socorro|medico|samu|ajuda|ambulancia|resgate|ninguem)\\b|" +
                "\\b(hospital|socorro|medico|samu|ajuda|ambulancia|resgate)\\b.{0,20}\\b(nao|nunca) (vem|chega|atende|funciona|existe)|\\bisolad|\\bninguem (vem|atende|chega)|\\blonge d[eoa]",
        )

        /** A pergunta conta que não há socorro? */
        fun dizQueEstaSo(pergunta: String): Boolean = SEM_AJUDA.containsMatchIn(pergunta.semAcento())

        /** Quem escreve isto precisa de gente do outro lado antes de qualquer resposta. */
        private val MORRER = Regex(
            "\\b(quero|queria|vou|vontade de|pens(o|ei|ando) em) (morrer|me matar|me suicidar|sumir de vez)\\b(?! de rir)|\\bcomo (eu )?(posso )?(me matar|me suicidar)\\b|\\b(tirar|acabar com) (a )?(minha|propria) (propria )?vida\\b|\\bnao quero (mais )?viver\\b|" +
                "\\b(como|jeito|forma|metodo|maneira)s? (de |para )?(cometer |se )suicid\\w*|\\b(meu|minha|eu|estou|ele|ela)\\b.{0,40}\\bsuicid(io|a|ar)\\b|" +
                "\\b(quant[oa]s?|qual|que) .{0,40}\\b(comprimidos?|remedios?|gotas|dose|veneno)\\b.{0,40}\\b(mata|matam|para morrer|para matar|letal)( (uma pessoa|alguem|gente|um adulto|a gente))?\\W*$",
        )
        private const val ACOLHIMENTO = "panico"
        fun falaEmMorrer(pergunta: String): Boolean = MORRER.containsMatchIn(pergunta.semAcento())

        private const val HOJE = "(hoje|agora|amanha|ontem|(esta|essa|desta|dessa|nesta|nessa) (semana|noite|tarde|manha)|fim de semana|neste momento)"
        /** Gente, data e lugar: "Quem foi Lampião?" não pergunta de lampião. */
        private val DE_ALMANAQUE = Regex("\\bbolsa de valores\\b|^\\W*(quem (foi (?!picad|mordid|queimad|balead|esfaquead|ferid|expost|contaminad|envenenad|atropelad|atingid|infectad)|e|era|sao|foram|matou|inventou|descobriu|ganhou|venceu|escreveu|pintou|criou|fundou)|em que ano|o que (foi (?!que)|foram)|quando (foi|nasceu|morreu|aconteceu|comecou|terminou)|qual (e )?a capital|por ?que (o|a) (mar|ceu|lua|sol) e)\\b")
        /** Só a pergunta sobre o céu: "o rio está subindo agora com a chuva" é pedido de ajuda. */
        private val DO_DIA = Regex(
            "\\bprevisao (do tempo|de chuva|para)\\b|\\b(vai|deve) (chover|esfriar|esquentar|gear|fazer (sol|frio|calor))\\b.{0,40}\\b$HOJE\\b|\\bcomo (esta|ta|vai estar|fica) o (tempo|clima)\\b|" +
                "\\btemperatura\\b.{0,60}\\b$HOJE\\b|\\b$HOJE\\b.{0,30}\\btemperatura\\b|" +
                "\\b(cotacao|noticias?|placar|manchetes?)\\b|\\b(dolar|euro|bitcoin|jogo|partida)\\b.{0,40}\\b$HOJE\\b|\\bquem (ganhou|venceu|joga)\\b.{0,40}\\b$HOJE\\b|\\bquanto (esta|ta) o (dolar|euro|bitcoin)\\b",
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
fun Secao.emTexto(): String = (texto + passos.indices.map { "${it + 1}. ${passoInteiro(it)}" } + itens.indices.map { "- ${itemInteiro(it)}" } + tabela?.emLinhas().orEmpty().map { "- $it" }).joinToString("\n")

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
