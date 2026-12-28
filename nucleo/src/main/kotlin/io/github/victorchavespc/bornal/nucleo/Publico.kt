package io.github.victorchavespc.bornal.nucleo

/**
 * De quem se fala: engasgo, RCP e dose mudam com a idade, e a IA menor já misturou a manobra de adulto com a de bebê.
 * Se a pergunta diz a idade e o guia tem parte para ela, as partes das outras idades não vão.
 */
internal enum class Publico {
    BEBE, CRIANCA, ADULTO;

    companion object {
        private const val POUCOS = "([1-9]|1[01]|um|dois|duas|tres|quatro|cinco|seis|sete|oito|nove|dez|onze)"
        // Sem acento, "bebe" também é de beber: "meu pai bebe" não é um bebê.
        private val E_BEBE = Regex("\\bbebê|\\bbebezinh[oa]|\\bnen[eéê][mn]?(?!\\p{L})|\\brec[eé]m[- ]nascid[oa]|\\b(o|os|meu|um|do|no|pro|ao|em|de|seu|nosso|este|esse|num) bebe\\b|\\b(de|tem|com) $POUCOS (m[eê]s|meses|semanas?|dias?) (de (idade|vida|nascid[oa]))|\\b(filh[oa]|menin[oa]|net[oa]|crian[cç]a)\\b.{0,12}\\b(de|tem|com) $POUCOS m[eê]s(es)?\\b")
        private val E_CRIANCA = Regex("\\bcriancas?\\b|\\bcriancinha|\\b(filh[oa]|menin[oa]|net[oa]|sobrinh[oa]|irmao|irma|alun[oa]|afilhad[oa])\\b.{0,15}\\b(de|tem|com) $POUCOS an(os|inhos)\\b")
        private val E_ADULTO = Regex("\\b(adult[oa]s?|marido|espos[oa]|mulher|homem|pai|mae|avo|vovo|idos[oa]|senhora?|chefe|patrao|namorad[oa]|colega|tio|tia|sogr[oa]|cunhad[oa])\\b")

        fun da(pergunta: String): Publico? {
            val simples = pergunta.semAcento()
            return when { E_BEBE.containsMatchIn(pergunta.lowercase()) -> BEBE; E_CRIANCA.containsMatchIn(simples) -> CRIANCA; E_ADULTO.containsMatchIn(simples) -> ADULTO; else -> null }
        }

        private val DOSE_DE = Regex("\\b(adulto|crianca|bebe)s?\\b")
        /** A linha da dose diz para quem é. */
        fun daDose(texto: String): Publico? = DOSE_DE.findAll(texto.semAcento()).map { it.groupValues[1] }.toSet().singleOrNull()?.let { if (it == "adulto") ADULTO else if (it == "bebe") BEBE else CRIANCA }

        private val COMECO = Regex("^(adulto|gravida|crianca|bebe|recem)\\b")
        private fun de(secao: Secao): Set<Publico> {
            val titulo = secao.titulo.semAcento()
            return when (COMECO.find(titulo)?.value) {
                "adulto" -> if ("crianca" in titulo) setOf(ADULTO, CRIANCA) else setOf(ADULTO)
                "gravida" -> setOf(ADULTO); "crianca" -> setOf(CRIANCA); "bebe", "recem" -> setOf(BEBE); else -> emptySet()
            }
        }

        /** As partes do guia que não são para a idade da pergunta. */
        fun deOutraIdade(guia: Guia, publico: Publico?): Set<Secao> {
            if (publico == null || guia.secoes.none { publico in de(it) }) return emptySet()
            return guia.secoes.filter { s -> de(s).let { it.isNotEmpty() && publico !in it } }.toSet()
        }
    }
}
