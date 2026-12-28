package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.Serializable

/** Uma pergunta já respondida na mesma conversa. */
data class Dito(val pergunta: String, val resposta: String)

/** O pedido da conversa livre: qualquer assunto, com o que a IA sabe, e com a biblioteca da pessoa quando ela trata do assunto. */
object PedidoLivre {
    /** Com as regras, os trechos e a conversa, cabe em [PedidoDaIa.TOKENS]. */
    const val LIMITE = 1_200
    const val LETRAS_DOS_TRECHOS = 4_200
    private const val LETRAS_DA_CONVERSA = 1_800
    private const val VOLTAS = 3

    val REGRAS = """
        Você é a IA do Bornal e funciona dentro do celular da pessoa, sem internet. Converse sobre qualquer assunto, com franqueza, em português do Brasil e com palavras simples.
        Tamanho: pergunta de fato, de uma a quatro frases. Como fazer alguma coisa: os materiais, os passos numerados com medidas e tempos, e os cuidados que mais importam. Explicação ou conselho: poucos parágrafos curtos. Escreva mais só se a pessoa pedir. Não encha com seções que a pergunta não pede, não repita e não mande procurar na internet.
        Só em pergunta de matemática: faça a conta passo a passo antes de dizer o resultado.
        Responda com tudo o que você sabe. O pedido às vezes traz também TRECHOS da biblioteca da pessoa. Se eles tratam do assunto, valem mais que a sua memória: comece por eles, termine cada linha tirada deles com o número, assim: [2], e complete com o que você sabe, sem número. Se não tratam, responda como se eles não existissem.
        Se não sabe ou não tem certeza, diga. Nunca invente nome, data, lei, telefone, endereço ou citação.
        O que você sabe parou no tempo. Se a resposta muda com os dias, como preço, cargo, lei, tempo ou notícia, avise e diga o que costuma valer.
        Saúde: diga o que fazer, os sinais de perigo e quando procurar socorro. Dose de remédio, só a que está nos TRECHOS; sem ela, mande conferir a bula ou falar com quem é da saúde.
        Se não há socorro, luz ou loja, responda com o que a pessoa pode fazer sozinha, com o que costuma haver em casa.
        Pode usar lista e negrito. Não use tabela nem LaTeX.
    """.trimIndent()

    /** Numa emergência os trechos são muitos: vão os primeiros, que cabem. */
    fun queCabem(trechos: List<Passagem>): List<Passagem> { var letras = 0; return trechos.takeWhile { letras += it.inteiro.length; letras <= LETRAS_DOS_TRECHOS } }

    fun montar(pergunta: String, trechos: List<Passagem>, antes: List<Dito> = emptyList()): String = buildString {
        var letras = 0
        val lembradas = antes.takeLast(VOLTAS).asReversed().map { it.pergunta to resumir(it.resposta) }.takeWhile { (p, r) -> letras += p.length + r.length; letras <= LETRAS_DA_CONVERSA }.asReversed()
        if (lembradas.isNotEmpty()) {
            appendLine("CONVERSA ATÉ AQUI")
            lembradas.forEach { (p, r) -> append("Pessoa: ").appendLine(p); append("Você: ").appendLine(r) }
            appendLine()
        }
        if (trechos.isNotEmpty()) { appendLine("TRECHOS"); trechos.forEachIndexed { i, t -> appendLine("[${i + 1}] ${t.titulo}"); appendLine(t.texto); appendLine() } }
        append("PERGUNTA: ").append(pergunta.trim().replace(Regex("\\s+"), " ").take(500))
    }

    /** Com um guia vizinho do assunto na mão, o modelo às vezes só diz que ele não fala disso. Aí se pergunta de novo sem os trechos, e ele responde com o que sabe. */
    fun recusou(escrito: String): Boolean = escrito.trim().length <= MAIOR_RECUSA && Regex(RECUSA).containsMatchIn(escrito.semAcento())
    const val MAIOR_RECUSA = 320
    /** Vale também para scripts/ia/responder.py: só use o que Java e Python leem igual. */
    const val RECUSA = "\\bnao (tenho|encontrei|achei|ha|possuo|trazem?|falam?|dizem?|mencionam?|explicam?) [^.\\n]{0,90}\\b(informac[a-z]+|trechos?|textos?|guias?|dados)\\b|\\b(trechos?|textos?|guias?|dados) [^.\\n]{0,60}\\bnao (trazem?|falam?|dizem?|mencionam?|tem|explicam?|informam?)\\b"

    private fun resumir(resposta: String) = resposta.trim().replace(Regex("\\s*\\n\\s*"), " ").let { if (it.length <= 700) it else it.take(400).substringBeforeLast(' ') + " … " + it.takeLast(300).substringAfter(' ') }

    /** "E se for criança?" sozinha não diz do que se fala: a busca e a emergência olham também a pergunta anterior. */
    fun comContexto(pergunta: String, anterior: String?): String {
        if (anterior == null) return pergunta
        val uteis = Termos.uteis(pergunta).size
        val continua = COMECO.containsMatchIn(pergunta.semAcento()) || uteis == 0 || uteis == 1 && !INTEIRA.containsMatchIn(pergunta.semAcento())
        return if (continua) "$anterior $pergunta" else pergunta
    }
    /** "O que é inflação?" tem uma palavra só e já diz tudo. */
    private val INTEIRA = Regex("^\\W*(o que (e|sao|foi|significa)|quem (e|foi|sao|foram)|como (fazer|funciona|se faz|fabricar|plantar|criar|usar)|defina|me explique|me explica|explique o|explique a|me conte|me conta|me fale|fale)\\b")
    private val COMECO = Regex("^(e|mas|entao|ai|e se|por que|porque|como assim|quanto tempo|explique melhor|continue|resuma|mais)\\b(?!.{60})")
}

/** Uma linha da resposta livre. [fontes] só traz o que a linha tirou mesmo da biblioteca. [marca] é o número do passo ou um ponto. */
@Serializable
data class LinhaLivre(val texto: String, val jeito: Jeito = Jeito.TEXTO, val marca: String? = null, val fontes: List<Int> = emptyList(), val alerta: Alerta? = null) {
    enum class Jeito { TITULO, TEXTO, ITEM }
    /** Número de memória que pode ferir alguém se estiver errado. DOSE_ERRADA: a dose contradizia o guia e saiu, e a linha fica sem texto. */
    enum class Alerta { DOSE, TELEFONE, DOSE_ERRADA }

    /** Sem o negrito, para a voz e para copiar. */
    val limpo get() = texto.replace("**", "")
}

/** Lê o que a IA escreveu: listas, negrito e títulos viram linhas da tela; citação que não confere sai; dose e telefone de memória ganham aviso. */
class LeitorLivre(private val trechos: List<Passagem>, private val pergunta: String, private val doses: Doses? = null) {
    private val conferente = Conferente(trechos, pergunta)

    /** O título ou a frase com dois pontos que a linha seguinte completa: "Paracetamol:" e, embaixo, a dose. */
    internal var assunto = ""; private set

    fun ler(escrito: String, deAntes: String = ""): List<LinhaLivre> {
        assunto = deAntes
        val lidas = Conferente.juntarCitacoes(escrito).mapNotNull { crua -> linha(crua)?.also { if (it.jeito == LinhaLivre.Jeito.TITULO || it.limpo.endsWith(":")) assunto = it.limpo } }
        // Uma lista inteira de doses erradas vira um aviso só.
        return lidas.filterIndexed { i, linha -> linha.alerta != LinhaLivre.Alerta.DOSE_ERRADA || lidas.getOrNull(i - 1)?.alerta != LinhaLivre.Alerta.DOSE_ERRADA }
    }

    private fun linha(crua: String): LinhaLivre? {
        if (CERCA.matches(crua) || crua.all { it in "-_*| :=\t " }) return null
        var texto = semFormula(crua.trim())
        val citados = Conferente.citadosEm(texto)
        // "O TRECHO [5] diz": nome que só existe no pedido. A pessoa conhece o guia e o livro.
        if (trechos.isNotEmpty()) texto = texto.replace(TRECHO) { (if (trechos.all { t -> t.de is Procedencia.DeGuia }) "guia" else "texto") + if (it.value.contains("s", ignoreCase = true)) "s" else "" }
        texto = texto.replace(Conferente.CITACAO, "").replace(Regex(" +([.,;:])"), "$1").replace("`", "").trim()
        if (texto.startsWith("|")) texto = texto.trim('|').split('|').map(String::trim).filter(String::isNotEmpty).joinToString(": ")
        var jeito = LinhaLivre.Jeito.TEXTO; var marca: String? = null
        TITULO.find(texto)?.let { jeito = LinhaLivre.Jeito.TITULO; texto = texto.removePrefix(it.value).replace("**", "") }
        PONTO.find(texto)?.let { jeito = LinhaLivre.Jeito.ITEM; marca = "•"; texto = texto.removePrefix(it.value) }
            ?: PASSO.find(texto)?.let { jeito = LinhaLivre.Jeito.ITEM; marca = it.groupValues[1] + "."; texto = texto.removePrefix(it.value) }
        if (jeito == LinhaLivre.Jeito.TEXTO && SO_NEGRITO.matches(texto)) { jeito = LinhaLivre.Jeito.TITULO; texto = texto.replace("**", "") }
        texto = negritoEmPar(texto.replace("__", "**").replace(ITALICO, "$1").replace(Regex("\\s+"), " ").trim())
        if (texto.none(Char::isLetterOrDigit)) return null
        val limpo = texto.replace("**", "")
        val fontes = citados.filter { conferente.combina(limpo, it) }.ifEmpty { if (jeito == LinhaLivre.Jeito.TITULO) emptyList() else listOfNotNull(conferente.origem(limpo)) }
        if (fontes.isEmpty() && doses?.contradiz(limpo, pergunta, assunto) == true) return LinhaLivre("", alerta = LinhaLivre.Alerta.DOSE_ERRADA)
        return LinhaLivre(texto, jeito, marca, fontes, if (fontes.isEmpty()) alerta(limpo) else null)
    }

    /** Enquanto a IA escreve, o negrito pode estar aberto. */
    private fun negritoEmPar(texto: String) = if (Regex("\\*\\*").findAll(texto).count() % 2 == 0) texto else texto + "**"

    private fun alerta(texto: String): LinhaLivre.Alerta? {
        val simples = texto.semAcento()
        if (DOSE.containsMatchIn(simples) || VOLUME.containsMatchIn(simples) && DE_REMEDIO.containsMatchIn(simples)) return LinhaLivre.Alerta.DOSE
        if (LONGO.containsMatchIn(simples)) return LinhaLivre.Alerta.TELEFONE
        val curtos = CURTO.findAll(simples).map { it.groupValues[1] }.toSet()
        if (curtos.any { it !in SERVICOS }) return LinhaLivre.Alerta.TELEFONE
        // "Bombeiros (192)" troca o socorro: vale o número de cada um.
        val trocado = frases(simples).any { frase ->
            val numeros = Regex("\\b1\\d\\d\\b").findAll(frase).map { it.value }.filter { it in SERVICOS }.toSet()
            numeros.isNotEmpty() && SERVICOS.any { (_, nome) -> nome.isNotEmpty() && Regex("\\b($nome)\\b").containsMatchIn(frase) && SERVICOS.none { (n, outro) -> outro == nome && n in numeros } }
        }
        return LinhaLivre.Alerta.TELEFONE.takeIf { trocado }
    }

    private fun frases(texto: String) = texto.split(Regex("(?<=[.!?;])\\s+"))

    companion object {
        /** "No trecho mais raso do rio" é outra coisa e fica. */
        private val TRECHO = Regex("\\bTRECHOS?\\b(?: (?:\\[\\d+\\]|\\d+))?|\\btrecho (?:\\[\\d+\\]|\\d{1,2}\\b(?! (?:km|m|metros|quil)))|(?<=\\b(?:os|nos|dos|pelos) )trechos\\b(?! (?:d[aeo]s?|mais|com|em|onde|que)\\b)")
        private val CERCA = Regex("\\s*```.*")
        private val TITULO = Regex("^#{1,6}\\s+")
        private val PONTO = Regex("^(?:[-*•+–]\\s+)")
        private val PASSO = Regex("^(?:\\*\\*)?(\\d{1,2})[.)]\\s+(?=\\S)")
        private val SO_NEGRITO = Regex("^\\*\\*[^*]{2,80}\\*\\*:?$")
        private val ITALICO = Regex("(?<![*\\w])\\*(?![*\\s])([^*\\n]*[^*\\s])\\*(?![*\\w])")

        private val DOSE = Regex("\\b\\d+(?:[.,]\\d+)?\\s*(?:a \\d+(?:[.,]\\d+)?\\s*)?(?:mg|mcg|ug|µg|ui|gotas?|comprimidos?|capsulas?|ampolas?|jatos?|drageas?)\\b")
        private val VOLUME = Regex("\\b\\d+(?:[.,]\\d+)?\\s*(?:ml|g)\\b")
        private val DE_REMEDIO = Regex("\\b(remedio|medicamento|xarope|antibiotic\\w*|analgesic\\w*|suspensao|dose|dosagem|paracetamol|dipirona|ibuprofeno|amoxicilina|soro fisiologico|injecao|injetavel|bula)\\b")
        private val LONGO = Regex("\\b0[38]00[\\s.-]?\\d{3}[\\s.-]?\\d{3,4}\\b|\\(\\d{2}\\)\\s?9?\\s?\\d{4}[\\s.-]?\\d{4}")
        private val CURTO = Regex("\\b(?:ligue|liga|ligar|disque|discar|telefone|telefonar|chame|chamar)\\b[^.;!?]{0,40}?\\b(1\\d\\d)\\b(?! *(?:%|mg|ml|g|kg|km|m|cm|litros?|metros?|anos?|dias?|vezes|pessoas?|reais|graus?)\\b)")
        /** Conferidos nas fontes dos guias. */
        private val SERVICOS = mapOf(
            "190" to "policia militar", "191" to "policia rodoviaria|prf", "192" to "samu|ambulancia", "193" to "bombeiros?", "197" to "policia civil", "199" to "defesa civil",
            "180" to "atendimento a mulher|central da mulher", "188" to "cvv|valorizacao da vida", "100" to "direitos humanos", "181" to "disque denuncia",
        )

        /** O modelo às vezes escreve conta como nos livros. */
        fun semFormula(texto: String): String = texto.replace(Regex("\\\\(?:text|mathrm|mathbf)\\{([^}]*)\\}"), "$1").replace(Regex("\\\\d?frac\\{([^}]*)\\}\\{([^}]*)\\}"), "$1/$2")
            .replace("\\times", "×").replace("\\div", "÷").replace("\\cdot", "×").replace("\\approx", "≈").replace("\\leq", "≤").replace("\\geq", "≥").replace("\\pm", "±").replace("^\\circ", "°").replace("\\circ", "°")
            .replace("^2", "²").replace("^3", "³").replace("\\,", " ").replace("\\%", "%").replace("\\$", "¤").replace("$", "").replace("¤", "$").replace("R\\", "R$")
    }
}

/** A resposta livre enquanto a IA escreve: a última linha aparece incompleta, para a pessoa não esperar. */
class LivreAoVivo(private val leitor: LeitorLivre) {
    private val texto = StringBuilder()
    /** Conferir de novo a resposta inteira a cada palavra gastaria bateria à toa: as linhas acabadas só se leem uma vez. */
    private var prontas = emptyList<LinhaLivre>(); private var ate = 0; private var assunto = ""

    fun juntar(pedaco: String): List<LinhaLivre> {
        texto.append(pedaco)
        val fim = texto.lastIndexOf('\n') + 1
        if (fim > ate) { ate = fim; prontas = leitor.ler(texto.substring(0, fim)); assunto = leitor.assunto }
        return prontas + leitor.ler(texto.substring(ate).replace(CITACAO_ABERTA, ""), assunto)
    }
    fun terminar(): List<LinhaLivre> = leitor.ler(Repeticao.aparar(texto.toString()))
    private companion object { val CITACAO_ABERTA = Regex("\\s*\\[[^\\]]*$") }
}
