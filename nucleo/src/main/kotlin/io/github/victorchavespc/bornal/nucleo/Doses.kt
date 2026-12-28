package io.github.victorchavespc.bornal.nucleo

/**
 * As doses de remédio escritas nos guias. Na conversa livre, a IA menor já deu ao paracetamol a dose da amoxicilina:
 * dose de remédio que está num guia só aparece se bater com ele. De remédio que nenhum guia traz, a tela só avisa que é de memória.
 */
class Doses(guias: List<Guia>) {
    private class Regra(val remedio: String, val publico: Publico?, val valor: Valor, val faixa: ClosedFloatingPointRange<Double>?)
    private data class Valor(val de: Double, val ate: Double, val porQuilo: Boolean)

    private val regras = guias.flatMap { g -> g.secoes.flatMap { s -> s.emTexto().lines().flatMap { linha -> daLinha(s.titulo, linha) } } }

    private fun daLinha(titulo: String, linha: String): List<Regra> {
        var remedios = remediosEm(titulo); var publico = Publico.daDose(titulo)
        return linha.semAcento().split(FIM_DE_FRASE).flatMap { frase ->
            remediosEm(frase).ifEmpty { null }?.let { remedios = it }
            Publico.daDose(frase)?.let { publico = it }
            val faixa = PESO_DA_FAIXA.find(frase)?.let { m -> m.groupValues[1].numero()..(m.groupValues[2].ifEmpty { "999" }.numero()) }
            valoresEm(frase).flatMap { v -> remedios.map { Regra(it, publico, v, faixa) } }
        }
    }

    /** Verdadeiro se a linha traz, para um remédio dos guias, uma dose que nenhum deles diz. [assunto]: o título ou a frase que a linha completa. */
    fun contradiz(linha: String, pergunta: String, assunto: String = ""): Boolean {
        var remedios = remediosEm(assunto).ifEmpty { remediosEm(pergunta) }
        val publicoDaLinha = Publico.daDose(linha) ?: Publico.daDose(assunto) ?: Publico.da(pergunta) ?: peso(pergunta)?.takeIf { it < 40 }?.let { Publico.CRIANCA }
        val pesoDaLinha = peso(assunto) ?: peso(pergunta)
        return linha.semAcento().split(FIM_DE_FRASE).any { frase ->
            remediosEm(frase).ifEmpty { null }?.let { remedios = it }
            val valores = valoresEm(frase); val publico = Publico.daDose(frase) ?: publicoDaLinha
            val valem = regras.filter { it.remedio in remedios && (it.publico == null || publico == null || (it.publico == Publico.ADULTO) == (publico == Publico.ADULTO)) }
            // "6 a 10 kg: 375 mg" vale pelo meio da faixa.
            val peso = PESO_DA_FAIXA.find(frase)?.let { m -> m.groupValues[1].numero().let { a -> (a + (m.groupValues[2].ifEmpty { null }?.numero() ?: (a + 2))) / 2 } } ?: peso(frase) ?: pesoDaLinha
            valem.isNotEmpty() && valores.any { v -> valem.none { bate(v, it, peso, POR_DIA.containsMatchIn(frase)) } }
        }
    }

    private fun bate(v: Valor, regra: Regra, peso: Double?, porDia: Boolean): Boolean {
        val certo = regra.valor
        if (v.porQuilo) return certo.porQuilo && v.ate <= certo.ate * FOLGA
        if (certo.porQuilo) return peso != null && v.ate <= certo.ate * peso * FOLGA * (if (porDia) VEZES_POR_DIA else 1) && v.de >= certo.de * peso * 0.6
        if (regra.faixa != null && peso != null && peso !in regra.faixa) return false
        return v.de >= certo.de * 0.99 && v.ate <= certo.ate * 1.01
    }

    companion object {
        private const val FOLGA = 1.05
        private const val VEZES_POR_DIA = 4
        private val NOMES = listOf(
            "paracetamol|tylenol" to "paracetamol", "dipirona|novalgina" to "dipirona", "ibuprofeno|advil" to "ibuprofeno", "aas|aspirina|acetilsalicilico" to "aas", "amoxicilina" to "amoxicilina", "cefalexina" to "cefalexina",
            "azitromicina" to "azitromicina", "doxiciclina" to "doxiciclina", "ciprofloxacin[oa]" to "ciprofloxacino", "metronidazol" to "metronidazol", "nitrofurantoina" to "nitrofurantoina", "clindamicina" to "clindamicina",
            "prednisolona" to "prednisolona", "zinco" to "zinco", "vitamina c" to "vitamina c", "loperamida" to "loperamida", "ivermectina" to "ivermectina", "albendazol" to "albendazol", "diclofenaco" to "diclofenaco",
        ).map { (como, nome) -> Regex("\\b($como)\\b") to nome }
        private const val N = "(\\d+(?:[.,]\\d+)?)"
        /** "500 mg", "200 a 400 mg", "500 mg a 1 g", "500/125 mg". Concentração ("250 mg em 5 ml") não é dose. */
        private val VALOR = Regex("(?<![\\d.,/])$N(?:\\s*[/+]\\s*\\d+)?\\s*(mg|mcg|g|gramas?)?(?:\\s*(?:a|ate|-|–)\\s*$N(?:\\s*[/+]\\s*\\d+)?)?\\s*(mg|mcg|g|gramas?)\\b(?!\\s*(?:/\\s*ml|em \\d+ ?ml|por ml|de (?:arroz|feijao|sal|acucar|agua)))(\\s*(?:por|/)\\s*(?:kg|quilo))?")
        private val SO_UM = Regex("(?<![\\d.,/])$N(?:\\s*[/+]\\s*\\d+)?\\s*(mg|mcg|g|gramas?)\\b(?!\\s*(?:/\\s*ml|em \\d+ ?ml|por ml|de (?:arroz|feijao|sal|acucar|agua)))(\\s*(?:por|/)\\s*(?:kg|quilo))?")
        private val PESO_DA_FAIXA = Regex("\\b$N(?: a $N)? ?(?:kg|quilos)(?: ou mais)?:")
        private val PESO = Regex("(?<!por )(?<!/)\\b$N ?(?:kg|quilos?)\\b")
        private val POR_DIA = Regex("\\b(por|ao|no) dia\\b|/dia|\\b24 ?(h|horas)\\b|\\bno total\\b")
        private val FIM_DE_FRASE = Regex("(?<=[.!?;])\\s+")

        private fun String.numero() = replace(',', '.').toDouble()
        private fun mg(numero: String, unidade: String) = numero.numero() * when (unidade) { "mg" -> 1.0; "mcg" -> 0.001; else -> 1000.0 }

        fun remediosEm(texto: String): Set<String> = texto.semAcento().let { t -> NOMES.filter { it.first.containsMatchIn(t) }.map { it.second }.toSet() }

        private fun valoresEm(texto: String): List<Valor> = VALOR.findAll(texto).flatMap { m ->
            val (de, uDe, ate, u, quilo) = m.destructured
            if (ate.isEmpty()) SO_UM.findAll(m.value).map { mg(it.groupValues[1], it.groupValues[2]).let { v -> Valor(v, v, quilo.isNotEmpty()) } }.toList()
            else listOf(Valor(mg(de, uDe.ifEmpty { u }), mg(ate, u), quilo.isNotEmpty()))
        }.toList()

        private fun peso(texto: String): Double? = PESO.find(texto.semAcento())?.groupValues?.get(1)?.numero()

        fun temDose(texto: String): Boolean = valoresEm(texto.semAcento()).isNotEmpty()

        /** Perguntou de um remédio: a parte do guia que só traz dose de outro não vai para a IA. */
        internal fun deOutroRemedio(guia: Guia, pergunta: String): Set<Secao> {
            val pedidos = remediosEm(pergunta).ifEmpty { return emptySet() }
            return guia.secoes.filter { s -> val texto = s.titulo + "\n" + s.emTexto(); val tem = remediosEm(texto); tem.isNotEmpty() && temDose(texto) && tem.none { it in pedidos } }.toSet()
        }
    }
}
