package io.github.victorchavespc.bornal.nucleo

/**
 * Números em palavras, para a voz gravada. O modelo que grava lê "2 horas" cada vez de um jeito, e numa dose isso é perigoso:
 * ele recebe "duas horas", e a conferência compara palavra por palavra.
 */
object PorExtenso {
    fun de(frase: String): String {
        var fala = frase
        CONTAS.forEach { (de, para) -> fala = fala.replace(de, para) }
        fala = SOLTAS.replace(fala) { SOLTA.getValue(it.value) + if (fala.substring(0, it.range.first).endsWith(" em ")) "s" else "" }
        fala = ESCALA.replace(fala) { "um para ${it.groupValues[1]}" }
        fala = ORDINAL.replace(fala) { achado -> ORDINAIS.getValue(achado.groupValues[1].toInt()).let { if (achado.groupValues[2] == "ª") it.dropLast(1) + "a" else it } }
        fala = CODIGO.replace(fala) { "${it.groupValues[1].map { letra -> LETRAS.getValue(letra) }.joinToString(" ")} ${inteiro(it.groupValues[2].toInt())}" }
        fala = NUMERO.replace(fala) { achado ->
            val (inteira, decimal) = achado.destructured
            val valor = inteira.replace(".", "").toInt()
            val feminino = decimal.isEmpty() && ehFeminino(fala.substring(achado.range.last + 1))
            inteiro(valor, feminino) + if (decimal.isEmpty()) "" else " vírgula " + decimal.takeWhile { it == '0' }.map { "zero " }.joinToString("") + decimal.dropWhile { it == '0' }.let { if (it.isEmpty()) "" else inteiro(it.toInt()) }
        }
        // "I" sozinho se confunde com "e", até de ouvido.
        fala = LETRA.replace(fala) { if (it.value == "I") "letra i" else LETRAS.getValue(it.value.single()) }
        fala = SIGLAS.replace(fala) { sigla -> sigla.value.map { LETRAS.getValue(it) }.joinToString(" ") }
        return fala.replace(" x ", " vezes ").replace("%", " por cento").replace(Regex(" {2,}"), " ").trim().replaceFirstChar(Char::uppercase)
    }

    /** O nome do que se conta diz o gênero. Pode vir depois de outro número: "de 2 em 2 horas", "1 ou 2 colheres". */
    private fun ehFeminino(resto: String): Boolean {
        val palavras = resto.takeWhile { it !in ".;:!?" }.split(' ').map { it.trim(',') }.filter { it.isNotEmpty() }
        val nome = palavras.dropWhile { it.all { c -> c.isDigit() || c == ',' || c == '.' } || it in LIGACOES }.firstOrNull() ?: return false
        return nome in FEMININAS
    }

    fun inteiro(n: Int, feminino: Boolean = false): String {
        require(n in 0..999_999) { "Número fora do que se grava: $n" }
        if (n >= 1000) {
            val resto = n % 1000
            val milhar = if (n / 1000 == 1) "mil" else "${inteiro(n / 1000, feminino)} mil"
            return if (resto == 0) milhar else milhar + (if (resto < 100 || resto % 100 == 0) " e " else " ") + inteiro(resto, feminino)
        }
        if (n == 100) return "cem"
        if (n > 100) return CENTENAS[n / 100].let { if (feminino && n >= 200) it.replace("entos", "entas") else it } + if (n % 100 == 0) "" else " e ${inteiro(n % 100, feminino)}"
        if (n >= 20) return DEZENAS[n / 10] + if (n % 10 == 0) "" else " e ${inteiro(n % 10, feminino)}"
        return if (feminino && n == 1) "uma" else if (feminino && n == 2) "duas" else ATE_19[n]
    }

    private val ATE_19 = "zero um dois três quatro cinco seis sete oito nove dez onze doze treze quatorze quinze dezesseis dezessete dezoito dezenove".split(' ')
    private val DEZENAS = "x x vinte trinta quarenta cinquenta sessenta setenta oitenta noventa".split(' ')
    private val CENTENAS = "x cento duzentos trezentos quatrocentos quinhentos seiscentos setecentos oitocentos novecentos".split(' ')
    private val ORDINAIS = "zero primeiro segundo terceiro quarto quinto sexto sétimo oitavo nono décimo".split(' ').withIndex().associate { it.index to it.value }
    private val LETRAS = mapOf(
        'A' to "á", 'B' to "bê", 'C' to "cê", 'D' to "dê", 'E' to "é", 'F' to "éfe", 'G' to "gê", 'H' to "agá", 'I' to "i", 'J' to "jota", 'K' to "cá", 'L' to "éle", 'M' to "ême", 'N' to "ene", 'O' to "ó", 'P' to "pê",
        'Q' to "quê", 'R' to "érre", 'S' to "ésse", 'T' to "tê", 'U' to "u", 'V' to "vê", 'W' to "dáblio", 'X' to "xis", 'Y' to "ípsilon", 'Z' to "zê",
    )
    /** As que se leem letra por letra. LED, PET, SUS, SAMU, DIU e CEP se leem como palavra. */
    private val SIGLAS = Regex("""\b(NPH|SMS|SOS|FM|AM|VHF|RG|PLB|HIV|CPF|CD)\b""")
    /** A letra que abre a linha de uma tabela, "B: longo, curto", e as do título "Letras de A a M". */
    private val LETRA = Regex("""^[A-Z](?=: )|(?<=^Letras de )[A-Z]|(?<=^Letras de [A-Z] a )[A-Z]$""")
    private val CONTAS = listOf(" mg/ml" to " miligrama por mililitro", " miligrama/ml" to " miligrama por mililitro", " = " to " dá ", " + " to " mais ", "500/125" to "500 mais 125", " mAh" to " miliampère-hora", "1 mg" to "1 miligrama", " mg" to " miligramas")
    /** Medida sem número antes: "a distância em km", "em cada gota ou ml". */
    private val SOLTA = mapOf("km" to "quilômetro", "cm" to "centímetro", "mm" to "milímetro", "ml" to "mililitro", "kg" to "quilo")
    private val SOLTAS = Regex("""(?<=\b(?:em|ou|por|cada) )(?:km|cm|mm|ml|kg)\b""")
    private val ESCALA = Regex("""\b1:(\d{1,3}\.\d{3})""")
    private val ORDINAL = Regex("""\b(\d{1,2})([ºª])""")
    private val CODIGO = Regex("""\b([A-Z]{1,3})(\d{1,2})\b""")
    private val NUMERO = Regex("""(\d{1,3}(?:\.\d{3})+|\d+)(?:,(\d+))?""")
    private val LIGACOES = setOf("em", "ou", "a", "e", "por", "para", "até")
    /** Só o que aparece depois de número nos guias. O teste reclama de palavra nova que não esteja aqui nem em [MASCULINAS]. */
    internal val FEMININAS = ("hora horas vez vezes semana semanas pessoa pessoas colher colheres gota gotas xícara xícaras medida medidas parte partes compressa compressas casa casas bandagem bandagens " +
        "atadura ataduras aplicação aplicações compressão compressões caloria calorias mão mãos folha folhas camada camadas tora toras gaze gazes fralda fraldas luz luzes lata latas batida batidas " +
        "galinha galinhas gema gemas semente sementes mulher mulheres contração contrações árvore árvores garrafa garrafas gravura páginas tampa tampas").split(' ').toSet()
    internal val MASCULINAS = ("metro metros miligrama miligramas dia dias mililitro mililitros litro litros minuto minutos ano anos mês meses quilo quilos grama gramas centímetro centímetros sopro sopros segundo segundos " +
        "micrograma microgramas jato jatos rolo quilômetro quilômetros palmo palmos pacote milímetro milímetros grau graus fio fios dedo dedos copo copos companheiro ovo ovos volt volts watt watts carrinho carrinhos nó nós").split(' ').toSet()
}
