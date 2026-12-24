package io.github.victorchavespc.bornal.nucleo

/**
 * Reduz a palavra ao radical, para "queimaduras" achar "queimadura".
 * Algoritmo público do projeto Snowball para o português: https://snowballstem.org/algorithms/portuguese/stemmer.html
 */
object Radical {
    private const val VOGAIS = "aeiouáéíóúâêô"

    fun portugues(palavra: String): String {
        val p = Palavra(palavra.replace("ã", "a~").replace("õ", "o~"))
        if (p.sufixo() || p.verbo()) {
            if (p.termina("i") && p.antes("i", "c") && p.emRv(1)) p.cortar(1)
        } else RESTOS.firstOrNull { p.termina(it) }?.let { if (p.emRv(it.length)) p.cortar(it.length) }
        when {
            listOf("e", "é", "ê").any(p::termina) -> if (p.emRv(1)) {
                p.cortar(1)
                if ((p.termina("u") && p.antes("u", "g") || p.termina("i") && p.antes("i", "c")) && p.emRv(1)) p.cortar(1)
            }
            p.termina("ç") -> { p.cortar(1); p.texto += "c" }
        }
        return p.texto.replace("a~", "ã").replace("o~", "õ")
    }

    private class Palavra(var texto: String) {
        private val rv: Int
        private val r1: Int
        private val r2: Int

        init {
            fun vogal(i: Int) = texto[i] in VOGAIS
            fun depois(de: Int, querVogal: Boolean): Int = (de until texto.length).firstOrNull { vogal(it) == querVogal }?.plus(1) ?: texto.length
            fun regiao(de: Int): Int = depois(de, true).let { if (it == texto.length && (it == 0 || !vogal(it - 1))) it else depois(it, false) }
            r1 = regiao(0)
            r2 = regiao(r1)
            rv = when {
                texto.length < 3 -> texto.length
                !vogal(1) -> depois(2, true)
                vogal(0) -> depois(2, false)
                else -> 3
            }
        }

        fun termina(fim: String) = texto.endsWith(fim)
        fun antes(fim: String, letras: String) = texto.endsWith(letras + fim)
        fun emRv(quantas: Int) = texto.length - quantas >= rv
        private fun emR1(quantas: Int) = texto.length - quantas >= r1
        private fun emR2(quantas: Int) = texto.length - quantas >= r2
        fun cortar(quantas: Int) { texto = texto.dropLast(quantas) }

        private fun cortarEmR2(fins: List<String>): String? = maior(fins)?.takeIf { emR2(it.length) }?.also { cortar(it.length) }
        private fun maior(fins: Collection<String>): String? = fins.filter(::termina).maxByOrNull(String::length)

        fun sufixo(): Boolean {
            val fim = maior(SUFIXOS.keys) ?: return false
            when (SUFIXOS.getValue(fim)) {
                Caso.APAGAR -> { if (!emR2(fim.length)) return false; cortar(fim.length) }
                Caso.LOGIA -> { if (!emR2(fim.length)) return false; cortar(fim.length); texto += "log" }
                Caso.UCAO -> { if (!emR2(fim.length)) return false; cortar(fim.length); texto += "u" }
                Caso.ENCIA -> { if (!emR2(fim.length)) return false; cortar(fim.length); texto += "ente" }
                Caso.AMENTE -> {
                    if (!emR1(fim.length)) return false
                    cortar(fim.length)
                    if (cortarEmR2(listOf("iv", "os", "ic", "ad")) == "iv") cortarEmR2(listOf("at"))
                }
                Caso.MENTE -> { if (!emR2(fim.length)) return false; cortar(fim.length); cortarEmR2(listOf("ante", "avel", "ível")) }
                Caso.IDADE -> { if (!emR2(fim.length)) return false; cortar(fim.length); cortarEmR2(listOf("abil", "ic", "iv")) }
                Caso.IVO -> { if (!emR2(fim.length)) return false; cortar(fim.length); cortarEmR2(listOf("at")) }
                Caso.IRA -> { if (!emRv(fim.length) || !antes(fim, "e")) return false; cortar(fim.length); texto += "ir" }
            }
            return true
        }

        fun verbo(): Boolean {
            // Só vale o fim que cabe inteiro na região: o maior deles.
            val fim = VERBOS.filter { termina(it) && emRv(it.length) }.maxByOrNull(String::length) ?: return false
            cortar(fim.length)
            return true
        }
    }

    private enum class Caso { APAGAR, LOGIA, UCAO, ENCIA, AMENTE, MENTE, IDADE, IVO, IRA }

    private val SUFIXOS: Map<String, Caso> = buildMap {
        fun por(caso: Caso, fins: String) = fins.split(' ').forEach { put(it, caso) }
        por(Caso.APAGAR, "eza ezas ico ica icos icas ismo ismos ável ível ista istas oso osa osos osas amento amentos imento imentos adora ador aça~o adoras adores aço~es ante antes ância")
        por(Caso.LOGIA, "logia logias")
        por(Caso.UCAO, "uça~o uço~es")
        por(Caso.ENCIA, "ência ências")
        por(Caso.AMENTE, "amente")
        por(Caso.MENTE, "mente")
        por(Caso.IDADE, "idade idades")
        por(Caso.IVO, "iva ivo ivas ivos")
        por(Caso.IRA, "ira iras")
    }

    private val VERBOS = (
        "ada ida ia aria eria iria ará ara erá era irá ava asse esse isse aste este iste ei arei erei irei am iam ariam eriam iriam aram eram iram avam em arem erem irem assem essem issem " +
            "ado ido ando endo indo ara~o era~o ira~o ar er ir as adas idas ias arias erias irias arás aras erás eras irás avas es ardes erdes irdes ares eres ires asses esses isses astes estes istes " +
            "is ais eis íeis aríeis eríeis iríeis áreis areis éreis ereis íreis ireis ásseis ésseis ísseis áveis ados idos ámos amos íamos aríamos eríamos iríamos áramos éramos íramos ávamos emos aremos " +
            "eremos iremos ássemos êssemos íssemos imos armos ermos irmos eu iu ou ira iras"
        ).split(' ')

    private val RESTOS = listOf("os", "a", "i", "o", "á", "í", "ó")
}
