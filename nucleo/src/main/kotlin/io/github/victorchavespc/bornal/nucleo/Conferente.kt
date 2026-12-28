package io.github.victorchavespc.bornal.nucleo

import kotlinx.serialization.Serializable

/** Uma linha aprovada. [literal]: a frase da fonte, mostrada junto quando a linha fala de dose de remédio. */
@Serializable
data class LinhaConferida(val texto: String, val fontes: List<Int>, val literal: String? = null)

/** [cortadas]: o que a IA escreveu e não estava nas fontes. Nada disso vai para a tela. */
@Serializable
data class RespostaConferida(val linhas: List<LinhaConferida>, val cortadas: Int = 0) {
    val achou get() = linhas.isNotEmpty()
}

/**
 * Confere cada linha da IA com os trechos que ela citou. Cada oração precisa se apoiar numa frase só da fonte: as mesmas palavras,
 * os mesmos números com as mesmas unidades, o mesmo "faça" ou "não faça" e a mesma condição ("só se", "acordado:").
 * Da pergunta só valem os fatos que cumprem uma condição ("criança:"). "Posso pôr gelo?" não pode virar "ponha gelo".
 */
class Conferente(trechos: List<Passagem>, pergunta: String) {
    enum class Motivo { SEM_FONTE, VAZIA, PALAVRA, SENTIDO, NUMERO, CONDICAO }

    private class Oracao(val termos: Set<String>, val nega: Boolean, val frase: Frase)
    /**
     * [condicoes]: o que vem antes de "criança:" ou "braço ou perna jorrando:"; basta uma. [herdadas]: as da frase anterior do mesmo passo, quando esta dá
     * uma dose ("Ninguém para orientar: 300 mg. São 3 comprimidos."). [depende]: a frase tem "se", "só", "salvo".
     */
    private class Frase(val texto: String, val termos: Set<String>, val medidas: Set<Medida>, val condicoes: List<Set<String>>, val depende: Boolean, val herdadas: List<Set<String>> = emptyList())
    private data class Medida(val numero: String, val unidade: String?)
    private class Ficha(val livres: Set<String>, val medidasDoTitulo: Set<Medida>, val oracoes: List<Oracao>, val frases: Set<String>)

    private val fichas = trechos.map { t ->
        val proibe = t.titulo.substringAfterLast(':').palavras().firstOrNull() in NEGA
        val oracoes = (t.texto.lines() + t.titulo.split(": ")).flatMap { linha ->
            // Em "Não faça", cada item proíbe. Só escapa a ordem que vem depois de um "não" escrito: "Não prove. Na dúvida, jogue fora."
            val dizNao = linha.palavras().firstOrNull() in NEGA
            var antes = emptyList<Set<String>>()
            frases(linha).flatMap { frase ->
                oracoes(frase, proibe && !(dizNao && frase.palavras().any { it in ORDENS }), antes.takeIf { DOSE.containsMatchIn(frase) }.orEmpty()).also { feitas -> feitas.firstOrNull()?.frase?.condicoes?.takeIf { it.isNotEmpty() }?.let { antes = it } }
            }
        }
        Ficha(termos(t.titulo), medidas(t.titulo), oracoes, t.texto.lines().flatMap(::frases).map(::soPalavras).toSet())
    }

    private val titulos = trechos.flatMap { it.titulo.split(": ") + it.titulo }.map(::soPalavras).toSet()
    private val fatos = termos(pergunta) + if (pergunta.palavras().any { it in DE_CRIANCA }) termos("criança") else emptySet()

    fun conferir(resposta: String): RespostaConferida {
        val linhas = mutableListOf<LinhaConferida>(); var cortadas = 0
        for (crua in juntarCitacoes(resposta)) {
            val (texto, ditos) = separar(crua) ?: continue
            val citados = if (reprovar(texto, ditos) == null) ditos else fonteCerta(texto, ditos) ?: ditos
            if (reprovar(texto, citados) == null) linhas += LinhaConferida(texto, citados, if (DOSE.containsMatchIn(texto)) literal(texto, citados) else null) else cortadas++
        }
        return RespostaConferida(linhas.distinctBy { it.texto }, cortadas)
    }

    /** O modelo às vezes copia a frase certa e erra o número do trecho. Só cópia palavra por palavra ganha a citação corrigida; linha sem citação, ou com número que não existe, continua cortada. */
    private fun fonteCerta(texto: String, ditos: List<Int>): List<Int>? {
        val copias = frases(texto).map(::soPalavras)
        if (ditos.isEmpty() || ditos.any { it - 1 !in fichas.indices } || copias.isEmpty() || copias.any { c -> c.count { it == ' ' } < 3 }) return null
        return fichas.indices.firstOrNull { fichas[it].frases.containsAll(copias) && reprovar(texto, listOf(it + 1)) == null }?.let { listOf(it + 1) }
    }

    /** Por que a linha seria cortada. Só a avaliação usa. */
    internal fun motivo(linha: String): Motivo? = separar(linha)?.let { (texto, citados) -> reprovar(texto, citados) }

    /** Na resposta livre, a citação só fica se a linha fala do que está no trecho, com os mesmos números e sem dizer o contrário. Dose passa pela conferência inteira: 500 mg de uma doença não valem para outra. */
    internal fun combina(texto: String, citado: Int): Boolean {
        val ficha = fichas.getOrNull(citado - 1) ?: return false
        return when (reprovar(texto, listOf(citado))) {
            null -> true
            Motivo.PALAVRA -> !DOSE.containsMatchIn(texto) && medidas(texto).all { m -> (ficha.oracoes.flatMap { it.frase.medidas } + ficha.medidasDoTitulo).any { it.numero == m.numero && (m.unidade == null || it.unidade == m.unidade) } } &&
                parecido(termos(texto) - NEUTROS, ficha.livres + ficha.oracoes.flatMap { it.termos }) >= 0.6
            else -> false
        }
    }

    /** De onde saiu uma linha que a IA copiou sem citar. Frase curta demais pode bater por acaso. */
    internal fun origem(texto: String): Int? = if ((termos(texto) - NEUTROS).size < 3) null else fichas.indices.firstOrNull { reprovar(texto, listOf(it + 1)) == null }?.plus(1)

    /** O texto da linha e os trechos que ela cita. Nulo se a linha não diz nada que precise de fonte. */
    private fun separar(crua: String): Pair<String, List<Int>>? {
        val linha = crua.replace("**", "").replace("`", "").trim().replace(MARCA_DE_LISTA, "")
        if (SEM_NADA in linha.semAcento()) return null
        val citados = citadosEm(linha)
        // "Sim," e "Não," respondem à pergunta, não repetem a fonte: fica só o que a fonte diz.
        val texto = linha.replace(CITACAO, "").replace(Regex("\\s+([.,;:])"), "$1").replace(Regex("\\s+"), " ").trim().replace(SIM_OU_NAO, "").replaceFirstChar(Char::uppercase)
        // Uma abertura como "Faça assim:" só apresenta o que vem depois.
        if (texto.none(Char::isLetterOrDigit) || citados.isEmpty() && texto.endsWith(":") && Termos.de(texto).size <= 4) return null
        return texto to citados
    }

    /** Nulo quando a linha pode ser mostrada. */
    private fun reprovar(texto: String, citados: List<Int>): Motivo? {
        val usadas = citados.map { fichas.getOrNull(it - 1) ?: return Motivo.SEM_FONTE }
        if (usadas.isEmpty()) return Motivo.SEM_FONTE
        // Título de trecho ou pergunta está na fonte, mas não responde nada: "Picada de jararaca: Onde tem soro?".
        if (frases(texto).all { it.endsWith("?") || soPalavras(it) in titulos }) return Motivo.VAZIA
        val livres = usadas.flatMap { it.livres }.toSet() + NEUTROS
        val naFonte = usadas.flatMap { it.oracoes }
        val doTitulo = usadas.flatMap { it.medidasDoTitulo }
        val termosDaLinha = termos(texto)
        for (frase in frases(texto)) for (oracao in oracoes(frase, false)) {
            val termos = oracao.termos - NEUTROS
            val medidas = medidas(oracao.frase.texto) - doTitulo.toSet()
            if (termos.isEmpty() && medidas.isEmpty()) continue
            // Pedir socorro nunca precisa de condição.
            if (!oracao.nega && termos == LIGAR && medidas.all { m -> m.numero in SOCORRO && naFonte.any { m in it.frase.medidas } }) continue
            val iguais = naFonte.filter { it.nega == oracao.nega }
            for (termo in termos - livres) if (iguais.none { termo in it.termos }) return if (naFonte.any { termo in it.termos }) Motivo.SENTIDO else Motivo.PALAVRA
            // O assunto do trecho ("dengue") pode aparecer na linha, mas sozinho não serve de apoio.
            val proprios = (termos - livres).ifEmpty { termos }
            fun apoia(o: Oracao) = parecido(proprios, o.termos) >= 0.6 || parecido(proprios, o.frase.termos) >= 0.75 && proprios.any { it in o.termos }
            val apoio = iguais.filter(::apoia)
            if (apoio.isEmpty()) return if (naFonte.any(::apoia)) Motivo.SENTIDO else Motivo.PALAVRA
            val comNumeros = apoio.filter { a -> medidas.all { m -> a.frase.medidas.any { it.numero == m.numero && (m.unidade == null || it.unidade == m.unidade) } } }
            if (comNumeros.isEmpty()) return Motivo.NUMERO
            val daLinha = oracao.frase
            fun vale(condicoes: List<Set<String>>, onde: Set<String>) = condicoes.isEmpty() || condicoes.any { c -> parecido(c, onde) >= 0.5 || parecido(c, fatos) > 0.5 }
            if (comNumeros.none { a -> (!a.frase.depende || daLinha.depende) && vale(a.frase.condicoes, daLinha.termos) && vale(a.frase.herdadas, termosDaLinha) }) return Motivo.CONDICAO
        }
        return null
    }

    private fun literal(texto: String, citados: List<Int>): String? {
        val termos = termos(texto)
        return citados.mapNotNull { fichas.getOrNull(it - 1) }.flatMap { it.oracoes }.map { it.frase }.filter { DOSE.containsMatchIn(it.texto) }.maxByOrNull { parecido(termos, it.termos) }?.texto
    }

    internal companion object {
        fun citadosEm(linha: String): List<Int> = CITACAO.findAll(linha).flatMap { NUMERO.findAll(it.value) }.mapNotNull { it.value.toIntOrNull() }.distinct().toList()

        private val MARCA_DE_LISTA = Regex("""^(?:#+\s*|[-*•]\s+|\d+[.)]\s+|passo\s+\d+\s*[:.]\s*)+""", RegexOption.IGNORE_CASE)
        val SIM_OU_NAO = Regex("""^(?:sim|n[ãa]o)\s*[,.:]\s+(?=\S)""", RegexOption.IGNORE_CASE)
        val CITACAO = Regex("""\[\s*(?:trechos?\s*)?\d+(?:\s*(?:,|e|;)\s*\d+)*\s*]""", RegexOption.IGNORE_CASE)
        val NUMERO = Regex("""\d+""")
        val DOSE = Regex("""\d+(?:[.,]\d+)?\s*(?:mg|mcg|µg|g|ml|mL|UI|gotas?|comprimidos?|c[áa]psulas?|jatos?|puffs?|sach[êe]s?|envelopes?)\b""", RegexOption.IGNORE_CASE)
        val PALAVRA_OU_NUMERO = Regex("""\d+(?:[.,]\d+)*|[\p{L}%]+""")
        val POR_EXTENSO = mapOf("dois" to "2", "duas" to "2", "tres" to "3", "quatro" to "4", "cinco" to "5", "seis" to "6", "sete" to "7", "oito" to "8", "nove" to "9", "dez" to "10", "quinze" to "15", "vinte" to "20", "trinta" to "30", "sessenta" to "60")
        const val SEM_NADA = "nao encontrei isso na biblioteca"

        val NEGA = setOf("nao", "nunca", "jamais", "evite", "evitar", "nem", "sem", "nada", "proibido", "proibida", "nenhum", "nenhuma", "fuja")
        val DEPENDE = setOf("se", "so", "caso", "quando", "somente", "apenas", "salvo", "exceto", "senao")

        /** A negação vale do "não" em diante: "sente a pessoa e não a deixe andar" manda sentar. */
        val ANTES_DA_NEGACAO = Regex("""(?:\s*[,;]\s*|\s+)(?:e\s+|mas\s+|ou\s+)?(?=(?:n[ãa]o|nunca|jamais|nem|sem|evite)\s)""", RegexOption.IGNORE_CASE)

        val ORDENS = ("ponha vire incline ligue leve saia deite molhe compare trate use procure aperte comece afaste incentive tire lave espere continue beba va chame fique proteja cubra entre veja solte " +
            "apite siga mantenha jogue").split(' ').toSet()

        /** Unidade trocada muda a dose: com elas, o número só vale se a fonte usa a mesma. */
        val UNIDADES = "segundo minuto hora dia semana mês ano gota litro ml mg g kg quilo grama cm metro km quilômetro vez tapa compressão colher copo medida grau xícara sopro % comprimido".split(' ').associate { Radical.portugues(it.semAcento()) to it }

        /** Verbos e apoios que não mudam o conselho sozinhos. */
        val NEUTROS = Termos.de(
            "tome tomar dê dar der tiver haver houver for estiver estar sente sentir contato suspeita faça fazer mantenha manter procure procurar siga seguir comece continue use usar deixe deixar evite evitar coloque ponha pôr verifique garanta tente lembre importante necessário sempre nunca jamais nada nenhum imediatamente logo rápido " +
                "sem com caso apenas somente vítima paciente local lugar situação durante enquanto primeiro segundo também outro outra outros vez vezes maneira possível",
        ).toSet()

        val LIGAR = Termos.de("ligue").toSet()
        val SOCORRO = setOf("192", "193", "199", "190")
        val DE_CRIANCA = setOf("filho", "filha", "filhos", "filhas", "menino", "menina", "bebe", "nene", "neto", "neta")

        /** Números ficam de fora: quem cuida deles são as [medidas]. */
        fun termos(texto: String): Set<String> = Termos.de(texto.palavras().filterNot { it in POR_EXTENSO || it[0].isDigit() }.joinToString(" ")).toSet()

        fun parecido(de: Set<String>, em: Set<String>) = if (de.isEmpty()) 1.0 else de.count { it in em }.toDouble() / de.size

        fun frases(texto: String) = texto.replace(Regex("""^\s*(?:\d+\.|-)\s+"""), "").split(Regex("""(?<=[.!?;])\s+""")).map(String::trim).filter { it.length > 1 }

        fun soPalavras(frase: String) = frase.palavras().joinToString(" ")

        /** O modelo maior às vezes escreve a frase em uma linha e o número do trecho na linha de baixo. */
        fun juntarCitacoes(resposta: String): List<String> = resposta.lines().filter(String::isNotBlank).fold(emptyList()) { prontas, linha ->
            val antes = prontas.lastOrNull()
            if (antes != null && linha.replace(CITACAO, "").none(Char::isLetterOrDigit) && CITACAO.containsMatchIn(linha) && !CITACAO.containsMatchIn(antes)) prontas.dropLast(1) + "$antes ${linha.trim()}"
            else prontas + linha
        }

        fun nega(frase: String) = frase.palavras().any { it in NEGA }

        private fun oracoes(texto: String, proibe: Boolean, herdadas: List<Set<String>> = emptyList()): List<Oracao> {
            // "Não respira: incline a cabeça" manda inclinar. "Não use: gelo, manteiga" continua proibindo.
            val depois = texto.substringAfter(':', "")
            val antes = if (depois.isBlank()) "" else texto.substringBefore(':')
            val condicoes = antes.split(if (", ou " in antes) ", ou " else " ou ").map { termos(it) - NEUTROS }.filter { it.isNotEmpty() }
            val ordem = depois.ifBlank { texto }
            val frase = Frase(texto, termos(texto), medidas(texto), condicoes, ordem.palavras().any { it in DEPENDE } || "a nao ser" in ordem.semAcento(), herdadas.takeIf { condicoes.isEmpty() }.orEmpty())
            val partes = if (nega(antes) && depois.palavras().firstOrNull() in ORDENS) listOf(antes, depois) else listOf(texto)
            return partes.flatMap { it.split(ANTES_DA_NEGACAO) }.filter { it.isNotBlank() }.map { Oracao(termos(it), proibe || nega(it), frase) }
        }

        private fun medidas(texto: String): Set<Medida> {
            val partes = PALAVRA_OU_NUMERO.findAll(texto).map { it.value }.toList()
            return partes.mapIndexedNotNull { i, parte ->
                val numero = if (parte[0].isDigit()) parte.replace(',', '.').trimEnd('.') else POR_EXTENSO[parte.semAcento()] ?: return@mapIndexedNotNull null
                Medida(numero, partes.getOrNull(i + 1)?.let { Radical.portugues(it.semAcento()) }?.takeIf { it in UNIDADES })
            }.toSet()
        }
    }
}
