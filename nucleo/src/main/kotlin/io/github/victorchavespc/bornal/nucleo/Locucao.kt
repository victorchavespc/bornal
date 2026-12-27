package io.github.victorchavespc.bornal.nucleo

/**
 * Texto escrito para os olhos vira texto para os ouvidos: telefone dito número por número, medida por extenso
 * e uma pausa no fim de cada frase. É o que mais pesa para a leitura não soar como máquina.
 */
object Locucao {
    /** [pausa]: silêncio depois do trecho, em milissegundos. */
    data class Trecho(val texto: String, val pausa: Int)

    fun de(texto: String): List<Trecho> {
        val trechos = mutableListOf<Trecho>()
        texto.lines().map(String::trim).filter(String::isNotEmpty).forEach { linha ->
            val frases = frases(porExtenso(linha))
            frases.forEachIndexed { i, frase -> trechos += Trecho(frase, if (i == frases.lastIndex) ENTRE_LINHAS else ENTRE_FRASES) }
        }
        return trechos.apply { if (isNotEmpty()) this[lastIndex] = last().copy(pausa = 0) }
    }

    /** Quebra em fim de frase, mas não em "1." nem em número com ponto. */
    private fun frases(linha: String): List<String> = linha.split(FIM_DE_FRASE).map(String::trim).filter { it.any(Char::isLetterOrDigit) }

    fun porExtenso(texto: String): String {
        var fala = texto.replace('\u00A0', ' ')
        fala = PASSO.replace(fala) { "Passo ${it.groupValues[1]}. " }
        fala = GRATUITO.replace(fala) { digitos(it.value) }
        fala = EMERGENCIA.replace(fala) { digitos(it.value) }
        fala = MEDIDAS_DE_AREA.replace(fala) { "${it.groupValues[1]} por ${it.groupValues[2]}" }
        fala = MEDIDA.replace(fala) { achado ->
            val (numero, unidade) = achado.destructured
            val (um, varios) = UNIDADES.getValue(unidade)
            "$numero ${if (numero.replace(',', '.').toDoubleOrNull()?.let { it < 2 } == true) um else varios}"
        }
        fala = SIGLAS.replace(fala) { SOLETRADAS.getValue(it.value) }
        return fala.replace(ENTRE_PARENTESES) { ", ${it.groupValues[1]}" }.replace(Regex(" {2,}"), " ").replace(Regex(" ,|,,"), ",").trim()
    }

    /** "192" vira "um nove dois"; "0800 722 6001", três blocos com uma pausa curta entre eles. */
    private fun digitos(numero: String) = numero.trim().split(Regex("[ -]+")).joinToString(", ") { bloco -> bloco.map { DIGITOS[it.digitToInt()] }.joinToString(" ") }

    private const val QUANTIDADES = "(?:(?:cm|mm|m|km|mg|g|kg|ml|l|L|h|min|s|V|W|a|x|por)\\b|vezes|compress|litro|metro|grau|grama|mililitro|miligrama|centímetro|dia|hora|minuto|segundo|pessoa|gota|rea|volt|watt|quil|ano|passo|página)"
    private const val ENTRE_FRASES = 260
    private const val ENTRE_LINHAS = 480
    private val DIGITOS = listOf("zero", "um", "dois", "três", "quatro", "cinco", "seis", "sete", "oito", "nove")
    private val PASSO = Regex("""^(\d{1,2})\. """)
    private val FIM_DE_FRASE = Regex("""(?<=[^\d\s][.!?…])\s+|(?<=\d[.!?])\s+(?=\p{Lu})(?<!^Passo \d{1,2}\. )""")
    private val GRATUITO = Regex("""\b0[38]00[ -]\d{3}[ -]\d{4}\b""")
    /** Telefone de emergência, e não quantidade: "180 ml" e "100 partes" ficam como números. Os que também são conta redonda só valem depois de "ligue" ou "disque". */
    private val EMERGENCIA = Regex("""(?<![\d.,:/-])\b(?:136|18[058]|19[0-3]|199)\b(?![.,:/-]?\d)(?! ?(?:$QUANTIDADES|%|°))|(?<=\b(?:[Ll]igue|[Dd]isque|[Ll]igar) )(?:100|112|125|911)\b""")
    private val MEDIDAS_DE_AREA = Regex("""(\d+) ?x ?(\d+)""")
    private val UNIDADES = mapOf(
        "cm" to ("centímetro" to "centímetros"), "mm" to ("milímetro" to "milímetros"), "m" to ("metro" to "metros"), "km" to ("quilômetro" to "quilômetros"),
        "mg" to ("miligrama" to "miligramas"), "g" to ("grama" to "gramas"), "kg" to ("quilo" to "quilos"), "ml" to ("mililitro" to "mililitros"), "L" to ("litro" to "litros"), "l" to ("litro" to "litros"),
        "h" to ("hora" to "horas"), "min" to ("minuto" to "minutos"), "km/h" to ("quilômetro por hora" to "quilômetros por hora"), "°C" to ("grau" to "graus"), "V" to ("volt" to "volts"), "W" to ("watt" to "watts"),
    )
    private val MEDIDA = Regex("""(\d[\d.,]*) ?(km/h|°C|cm|mm|km|mg|kg|ml|min|m|g|L|l|h|V|W)(?![\p{L}\d/])""")
    /** Só as que a voz do celular costuma ler como palavra ou de jeito estranho. */
    private val SOLETRADAS = mapOf("RCP" to "erre cê pê", "DEA" to "dê é á", "AVC" to "á vê cê", "CVV" to "cê vê vê", "GPS" to "gê pê ésse", "AAS" to "á á ésse", "PX" to "pê xis", "USB" to "u ésse bê", "OMS" to "ó ême ésse")
    private val SIGLAS = Regex("""\b(${SOLETRADAS.keys.joinToString("|")})\b""")
    private val ENTRE_PARENTESES = Regex(""" ?\(([^()]+)\)""")
}
